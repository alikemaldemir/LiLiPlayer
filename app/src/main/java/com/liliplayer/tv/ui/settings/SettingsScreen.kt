package com.liliplayer.tv.ui.settings

import com.liliplayer.tv.ui.i18n.I18n
import com.liliplayer.tv.ui.i18n.Lang

import androidx.compose.foundation.layout.fillMaxWidth
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import com.liliplayer.tv.domain.Hidden
import com.liliplayer.tv.ui.components.showConfirm
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import com.liliplayer.tv.ui.components.FocusableSurface
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import com.liliplayer.tv.ui.i18n.Text
import com.liliplayer.tv.cloud.CloudConfig
import com.liliplayer.tv.update.BuildConfigInfo
import com.liliplayer.tv.update.UpdateState
import com.liliplayer.tv.cloud.CloudState
import com.liliplayer.tv.cloud.formatNumber
import com.liliplayer.tv.domain.Profile
import com.liliplayer.tv.domain.ProfileType
import com.liliplayer.tv.ui.components.RequestFocus
import com.liliplayer.tv.ui.components.TextButton
import com.liliplayer.tv.ui.components.showInput
import com.liliplayer.tv.ui.main.MainViewModel
import com.liliplayer.tv.ui.theme.LiLiColors
import com.liliplayer.tv.ui.theme.LiLiDimens

/** Ortalanmış metin. */
@Composable
private fun CText(
    text: String,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    style: androidx.compose.ui.text.TextStyle = androidx.tv.material3.LocalTextStyle.current,
) {
    Text(text, modifier.fillMaxWidth(), color = color, style = style,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}

/** İçerik en çok 720 dp genişlikte ve sayfanın ortasında durur. */
@Composable
private fun centeredPadding(): PaddingValues {
    val widthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val side = ((widthDp - LiLiDimens.RailCollapsed.value - 720f) / 2f).coerceAtLeast(24f).dp
    return PaddingValues(horizontal = side, vertical = LiLiDimens.SafeVertical)
}

@Composable
fun SettingsScreen(model: MainViewModel) {
    var confirmDelete by remember { mutableLongStateOf(0L) }
    var managing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val cloudState by model.cloud.state.collectAsState()
    val cloudNotice by model.cloud.notice.collectAsState()
    val updateState by model.updater.state.collectAsState()
    val cloudFocus = remember { FocusRequester() }
    val cloudConnected = cloudState is CloudState.Connected
    var cloudSeen by remember { mutableStateOf(cloudConnected) }
    LaunchedEffect(cloudConnected) {
        // Düğme değişince (Bağlan <-> Eşitle) odak kaybolmasın.
        if (cloudSeen != cloudConnected) {
            cloudSeen = cloudConnected
            withFrameNanos { }
            withFrameNanos { }
            runCatching { cloudFocus.requestFocus() }
        }
    }
    // PIN tanımlıysa önce doğrulat.
    fun withPin(action: () -> Unit) {
        if (model.pin.isEmpty()) action()
        else showInput(context, "Ebeveyn PIN'i", "", number = true) {
            if (it == model.pin) action()
            else Toast.makeText(context, I18n.tr("PIN yanlış"), Toast.LENGTH_SHORT).show()
        }
    }
    if (managing) {
        HiddenScreen(model, onClose = { managing = false })
        return
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = centeredPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Dil seçimi en üstte, hemen görünür: seçince tüm uygulama anında o dile geçer.
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CText("Dil / Language", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Lang.values().forEach { option ->
                        TextButton(option.label, { I18n.set(context, option) }, selected = I18n.lang == option)
                    }
                }
            }
        }
        item { CText("IPTV Listesi", style = MaterialTheme.typography.headlineSmall) }
        if (model.active != null) {
            item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { TextButton("Listeyi Yenile", model::reload) } }
        }
        item { CText("Ebeveyn ve İçerik Ayarları", style = MaterialTheme.typography.titleMedium) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                if (model.active != null) {
                    TextButton("Kategori / Kanal Gizle", { withPin { managing = true } })
                }
                TextButton(if (model.pin.isEmpty()) "PIN Belirle" else "PIN Değiştir", {
                    withPin {
                        showInput(context, "Yeni 4 haneli PIN", "", number = true) {
                            if (it.length == 4 && it.all(Char::isDigit)) model.updatePin(it)
                            else Toast.makeText(context, I18n.tr("PIN 4 rakam olmalı"), Toast.LENGTH_SHORT).show()
                        }
                    }
                })
                if (model.pin.isNotEmpty()) {
                    TextButton("PIN Kaldır", {
                        withPin {
                            runCatching { cloudFocus.requestFocus() }
                            model.updatePin("")
                        }
                    })
                }
            }
        }
        if (model.active != null) {
            item {
                TextButton("Son İzlenenleri Temizle", {
                    showConfirm(context, "İzleme geçmişi silinsin mi?", "Temizle", model::clearHistory)
                })
            }
        }
        item { CText("LiLiPlayer Cloud", style = MaterialTheme.typography.titleMedium) }
        item {
            val connected = cloudState as? CloudState.Connected
            CText(
                when {
                    cloudState is CloudState.Connecting -> "Bağlanıyor…"
                    connected == null -> "Bağlı değil. İsteğe bağlıdır; Cloud olmadan da profil ekleyebilirsiniz."
                    connected.syncing -> "Bağlı  •  eşitleniyor…"
                    connected.lastSyncAt > 0 -> "Bağlı  •  son eşitleme: " +
                        java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault())
                            .format(java.util.Date(connected.lastSyncAt))
                    else -> "Bağlı  •  henüz eşitlenmedi"
                },
                color = LiLiColors.Muted,
            )
        }
        (cloudState as? CloudState.Connected)?.let { connected ->
            item { CText("Cihaz numaranız", style = MaterialTheme.typography.bodySmall, color = LiLiColors.Muted) }
            item {
                CText(formatNumber(connected.number), style = MaterialTheme.typography.displayMedium,
                    color = LiLiColors.Turquoise)
            }
            item {
                CText("Telefon veya bilgisayardan ${CloudConfig.PANEL_URL} adresini açın, bu numarayı ve IPTV " +
                    "bilgilerinizi girin. Liste birkaç dakika içinde buraya gelir.", color = LiLiColors.Muted)
            }
            if (!model.cloudStable) {
                item {
                    CText("Uyarı: Bu cihazda numara kalıcı üretilemedi. Uygulama silinip kurulursa numara değişir.",
                        color = LiLiColors.Turquoise)
                }
            }
        }
        if (cloudNotice.isNotEmpty()) item { CText(cloudNotice, color = LiLiColors.Turquoise) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                if (cloudState is CloudState.Connected) {
                    TextButton("Şimdi Eşitle", model.cloud::syncNow, Modifier.focusRequester(cloudFocus))
                    TextButton("Bağlantıyı Kes", {
                        showConfirm(context, "Buluttan bağlantı kesilsin mi? Sunucudaki liste silinir.", "Kes",
                            model.cloud::disconnectNow)
                    })
                } else {
                    TextButton("Buluta Bağlan", model.cloud::connect, Modifier.focusRequester(cloudFocus))
                }
            }
        }
        item { CText("Uygulama Güncellemesi", style = MaterialTheme.typography.titleMedium) }
        item {
            CText(
                when (val u = updateState) {
                    UpdateState.Idle -> "Sürüm ${BuildConfigInfo.versionName(context)}"
                    UpdateState.Checking -> "Denetleniyor…"
                    UpdateState.UpToDate -> "Sürüm ${BuildConfigInfo.versionName(context)}  •  güncel"
                    is UpdateState.Available -> "Yeni sürüm var: ${u.info.versionName}" +
                        (if (u.info.notes.isNotEmpty()) "\n${u.info.notes}" else "")
                    is UpdateState.Downloading -> "İndiriliyor… %${u.percent}"
                    is UpdateState.Installing -> if (u.needsPermission) {
                        "Kurulum izni gerekli. Açılan ayarda LiLiPlayer için izni açıp geri dönün, sonra tekrar \"Güncelle\"ye basın."
                    } else "Kurulum ekranı açıldı. \"Kur\"a basın."
                    is UpdateState.Failed -> u.message
                },
                color = LiLiColors.Muted,
            )
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                val busy = updateState is UpdateState.Checking || updateState is UpdateState.Downloading
                if (!busy) TextButton("Güncellemeleri Denetle", model.updater::check)
                if (updateState is UpdateState.Available || (updateState as? UpdateState.Installing)?.needsPermission == true) {
                    TextButton("Güncelle", model.updater::downloadAndInstall)
                }
            }
        }
        item { CText("Profiller", style = MaterialTheme.typography.titleMedium) }
        items(model.profiles, key = { it.id }) { profile ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                val isActive = profile.id == model.active?.id
                TextButton(
                    (if (isActive) "✓ " else "") + (if (profile.cloudId.isNotEmpty()) "[Cloud] " else "") +
                        "${profile.name}  (${profile.type})",
                    { if (!isActive) model.activate(profile) },
                    Modifier.width(360.dp),
                    selected = isActive,
                )
                if (profile.cloudId.isNotEmpty()) {
                    TextButton("Siteden yönetilir", {
                        Toast.makeText(context,
                            I18n.tr("Bu liste siteden yönetilir. Kaldırmak için sitede \"Listeyi TV'den kaldır\"a basın veya bağlantıyı kesin."),
                            Toast.LENGTH_LONG).show()
                    })
                } else TextButton(if (confirmDelete == profile.id) "Silmek için tekrar bas" else "Sil", {
                    if (confirmDelete == profile.id) {
                        // Odaklı satır silineceği için odağı önce güvenli bir yere taşı.
                        runCatching { cloudFocus.requestFocus() }
                        model.deleteProfile(profile)
                    } else confirmDelete = profile.id
                })
            }
        }
        item {
            CText(
                when {
                    model.loading -> "İçerik yükleniyor…"
                    model.error != null -> model.error.orEmpty()
                    model.active != null -> "${model.catalog.live.items.size} kanal, " +
                        "${model.catalog.movies.items.size} film, ${model.catalog.series.items.size} dizi"
                    else -> "Henüz liste yok. Cloud numaranızla siteden ekleyin."
                },
                color = LiLiColors.Muted,
            )
        }
        item {
            val crash = remember {
                context.getSharedPreferences("liliplayer", Context.MODE_PRIVATE).getString("crash", null)
            }
            if (crash != null) {
                TextButton("Son Hata Raporunu Göster", { showConfirm(context, crash, "Tamam") {} })
            }
        }
        item {
            CText("LiLiPlayer  •  Developer: Ali Kemal Demir", style = MaterialTheme.typography.bodySmall,
                color = LiLiColors.Turquoise)
        }
        item {
            CText("Yalnızca erişim hakkınız olan yayınları ekleyin. LiLiPlayer içerik sağlamaz.",
                style = MaterialTheme.typography.bodySmall, color = LiLiColors.Muted)
        }
    }
}

@Composable
private fun HiddenScreen(model: MainViewModel, onClose: () -> Unit) {
    val first = remember { FocusRequester() }
    val all = model.allCatalog
    val groups = listOf(
        Triple("live", "Canlı TV Kategorileri", all.live),
        Triple("movies", "Film Kategorileri", all.movies),
        Triple("series", "Dizi Kategorileri", all.series),
    )
    val hiddenChannels = all.live.items.filter { Hidden.item(it.id) in model.hidden }
    BackHandler(onBack = onClose)
    RequestFocus(first)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = centeredPadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { TextButton("‹ Geri", onClose, Modifier.focusRequester(first)) }
        item { Text("OK ile gizle veya göster.", color = LiLiColors.Muted) }
        if (hiddenChannels.isNotEmpty()) {
            item { Text("Gizlenen Kanallar", style = MaterialTheme.typography.titleMedium) }
            items(hiddenChannels, key = { "h" + it.id }) { channel ->
                TextButton("Göster: ${channel.title}", {
                    first.requestFocus()
                    model.setHidden(Hidden.item(channel.id), false)
                }, Modifier.width(520.dp))
            }
        }
        groups.forEach { (shelf, title, content) ->
            item(key = "t$shelf") { Text(title, style = MaterialTheme.typography.titleMedium) }
            items(content.categories, key = { shelf + ":" + it.id }) { category ->
                val key = Hidden.category(shelf, category.id)
                val isHidden = key in model.hidden
                TextButton(
                    (if (isHidden) "✕ GİZLİ   " else "✓ Görünür   ") + category.name,
                    { model.setHidden(key, !isHidden) },
                    Modifier.width(520.dp),
                )
            }
        }
    }
}
