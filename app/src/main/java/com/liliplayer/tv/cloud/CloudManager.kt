package com.liliplayer.tv.cloud

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/** Cihaz numarası ve bağlı olup olmadığı. Numara gizli bir anahtardır (TV'de gösterilir); Android'de bkz. AndroidCloudStore. */
interface DeviceStore {
    /** 12 haneli büyük onaltılık numara. Bağlantı kesilse de aynı kalır. */
    fun deviceNumber(): String
    /** false: numara ANDROID_ID'den türetilemedi, rastgele üretildi (uygulama verisi silinirse değişir). */
    val stableNumber: Boolean
    fun isConnected(): Boolean
    fun setConnected(value: Boolean)
}

data class LocalCloudProfile(val id: Long, val cloudId: String, val revision: Long)

/** Buluttan gelen profilin yerel veritabanına yazılması (Room'a bağlanır). */
interface ProfileSink {
    suspend fun current(): LocalCloudProfile?
    /** Ekler veya aynı bulut profilini günceller. @return yerel profil kimliği */
    suspend fun install(profile: CloudProfile): Long
    suspend fun remove()
    /** Bağlantı kesildi: profil yerel profil olarak kalır. Birden çok çağrılabilir. */
    suspend fun detach()
}

sealed interface CloudState {
    data object Disconnected : CloudState
    /** Sunucuya kayıt olunuyor. */
    data object Connecting : CloudState
    data class Connected(val number: String, val lastSyncAt: Long, val syncing: Boolean) : CloudState
}

class CloudManager(
    private val api: CloudApi,
    private val store: DeviceStore,
    private val sink: ProfileSink,
    private val meta: DeviceMeta,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow<CloudState>(
        if (store.isConnected()) CloudState.Connected(store.deviceNumber(), 0, false) else CloudState.Disconnected,
    )
    val state: StateFlow<CloudState> = _state

    /** Kullanıcıya gösterilecek son bilgi/uyarı (boşsa yok). */
    private val _notice = MutableStateFlow("")
    val notice: StateFlow<String> = _notice

    /** Yeni bir bulut profili kuruldu: arayüz bu profile geçmelidir. Değer yerel profil kimliğidir. */
    private val _installed = MutableSharedFlow<Long>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val installed: SharedFlow<Long> = _installed

    private val syncLock = Mutex()
    private var autoJob: Job? = null

    /** Numarayı sunucuya kaydeder ve bağlı duruma geçer. Profil siteden gönderilince buraya gelir. */
    fun connect() {
        if (_state.value !is CloudState.Disconnected) return
        _notice.value = ""
        _state.value = CloudState.Connecting
        scope.launch {
            val number = store.deviceNumber()
            try {
                withContext(io) { api.register(number, meta) }
                store.setConnected(true)
                _state.value = CloudState.Connected(number, 0, false)
                sync()
            } catch (e: CancellationException) {
                throw e
            } catch (e: CloudException) {
                _notice.value = CloudMessages.forError(e.kind)
                _state.value = CloudState.Disconnected
            }
        }
    }

    /** Atanmış profili kontrol eder; değiştiyse çeker ve yerel profile yazar. */
    suspend fun sync() {
        syncLock.withLock {
            if (!store.isConnected()) {
                if (_state.value is CloudState.Connected) _state.value = CloudState.Disconnected
                return
            }
            val number = store.deviceNumber()
            _state.value = CloudState.Connected(number, lastSyncAt(), true)
            try {
                val remote = withContext(io) { api.sync(number) }
                val local = sink.current()
                when (decideSync(remote, local?.cloudId.orEmpty(), local?.revision ?: 0)) {
                    SyncAction.None -> Unit
                    SyncAction.Remove -> {
                        sink.remove()
                        _notice.value = "Siteden liste kaldırıldı. Bulut profili silindi."
                    }
                    SyncAction.Fetch -> {
                        val profile = withContext(io) { api.profile(number) }
                        // null: o sırada liste kaldırıldı; bir sonraki eşitleme düzeltir.
                        if (profile != null) {
                            if (isUsableProfile(profile)) {
                                val id = sink.install(profile)
                                if (local == null || local.cloudId != profile.profileId) _installed.tryEmit(id)
                                _notice.value = ""
                            } else {
                                _notice.value = "Siteden gelen liste eksik veya geçersiz; kaydedilmedi."
                            }
                        }
                    }
                }
                _state.value = CloudState.Connected(number, clock(), false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: CloudException) {
                if (e.kind == CloudErrorKind.UNAUTHORIZED) {
                    // Kayıt sunucudan silinmiş (ör. yönetici sildi). Profil, kullanıcı verisi kaybolmasın diye yerel kalır.
                    store.setConnected(false)
                    sink.detach()
                    _state.value = CloudState.Disconnected
                    _notice.value = "Bu cihazın bulut kaydı kaldırılmış; bağlantı kesildi. Liste cihazda yerel olarak kaldı."
                } else {
                    _state.value = CloudState.Connected(number, lastSyncAt(), false)
                    _notice.value = CloudMessages.forError(e.kind)
                }
            }
        }
    }

    private fun lastSyncAt(): Long = (_state.value as? CloudState.Connected)?.lastSyncAt ?: 0

    fun syncNow() {
        scope.launch { sync() }
    }

    /**
     * Kullanıcı bağlantıyı keser: sunucudaki kayıt ve liste silinmeye çalışılır, profil cihazda yerel olarak kalır.
     * Sunucuya ulaşılamazsa yine de yerelde kesilir ve kullanıcıya söylenir.
     */
    suspend fun disconnect() {
        syncLock.withLock {
            val number = store.deviceNumber()
            var serverRemoved = true
            try {
                withContext(io) { api.disconnect(number) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: CloudException) {
                // 401: sunucuda zaten yok. Diğerleri: silinemedi.
                if (e.kind != CloudErrorKind.UNAUTHORIZED) serverRemoved = false
            }
            store.setConnected(false)
            sink.detach()
            _state.value = CloudState.Disconnected
            _notice.value = if (serverRemoved) "Bağlantı kesildi. Liste cihazda yerel olarak kaldı."
            else "Bağlantı kesildi ama sunucudaki kayıt silinemedi (internet yok). Liste cihazda yerel olarak kaldı."
        }
    }

    /** Arayüzden çağrılır (suspend olmayan sarmalayıcı). */
    fun disconnectNow() {
        scope.launch { disconnect() }
    }

    /** Bağlıyken düzenli aralıkla eşitler. Tekrar çağrılırsa ikinci döngü açılmaz. */
    fun startAutoSync(intervalMs: Long = CloudConfig.SYNC_INTERVAL_MS) {
        if (autoJob?.isActive == true) return
        autoJob = scope.launch {
            // Bağlı değilken "[Panel]" işaretli ve silinemeyen profil kalmasın (ör. eski sürümden kalan).
            if (_state.value is CloudState.Disconnected) sink.detach()
            while (isActive) {
                if (_state.value is CloudState.Connected) sync()
                delay(intervalMs)
            }
        }
    }
}
