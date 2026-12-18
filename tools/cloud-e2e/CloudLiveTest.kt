// LiLiPlayer Cloud istemcisinin (CloudApi + CloudManager) gerçek bir yerel Worker'a karşı uçtan uca testi.
// Android gerektirmez; JVM'de çalışır. Kullanım için README.md'ye bakın.
import com.liliplayer.tv.cloud.CloudApi
import com.liliplayer.tv.cloud.CloudErrorKind
import com.liliplayer.tv.cloud.CloudException
import com.liliplayer.tv.cloud.CloudManager
import com.liliplayer.tv.cloud.CloudProfile
import com.liliplayer.tv.cloud.CloudState
import com.liliplayer.tv.cloud.DeviceMeta
import com.liliplayer.tv.cloud.Json
import com.liliplayer.tv.cloud.LocalCloudProfile
import com.liliplayer.tv.cloud.ProfileSink
import com.liliplayer.tv.cloud.DeviceStore
import com.liliplayer.tv.cloud.formatNumber
import com.liliplayer.tv.cloud.randomDeviceNumber
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.net.InetSocketAddress
import java.net.URI
import java.security.SecureRandom
import java.util.concurrent.CopyOnWriteArrayList

var failures = 0
fun check(name: String, ok: Boolean, extra: String = "") {
    println((if (ok) "PASS " else "FAIL ") + name + (if (!ok && extra.isNotEmpty()) "  -> $extra" else ""))
    if (!ok) failures++
}

// Sınama verisindeki "gizli" değerler: hiçbiri logda/çıktıda görünmemeli.
const val S_HOST = "live-sentinel-61.example.test"
const val S_USER = "kullanıcı-sentinel-61"
const val S_PASS = "P@ss\"w\\ord/ 😀 ü-sentinel-61"
const val S_PASS2 = "Yeni-Parola-sentinel-62"

lateinit var backendDir: File
fun sql(query: String) {
    val p = ProcessBuilder("npx", "wrangler", "d1", "execute", "liliplayer-db", "--local", "--command", query)
        .directory(backendDir).redirectErrorStream(true).also { it.environment()["CI"] = "1"; it.environment()["WRANGLER_SEND_METRICS"] = "false" }.start()
    p.inputStream.readBytes(); p.waitFor()
}

/** Herkese açık site + yönetici tarafını taklit eder (tarayıcının yaptığı çağrılar). */
class Site(private val base: String, private val adminKey: String) {
    private val http = java.net.http.HttpClient.newHttpClient()

    fun call(method: String, path: String, body: Map<String, Any?>? = null, bearer: String? = null): Pair<Int, Map<String, Any?>?> {
        val publisher = if (body != null) java.net.http.HttpRequest.BodyPublishers.ofString(Json.encode(body)) else java.net.http.HttpRequest.BodyPublishers.noBody()
        val builder = java.net.http.HttpRequest.newBuilder(URI.create(base + path)).method(method, publisher).header("Accept", "application/json")
        if (body != null) builder.header("Content-Type", "application/json")
        if (bearer != null) builder.header("Authorization", "Bearer $bearer")
        val response = http.send(builder.build(), java.net.http.HttpResponse.BodyHandlers.ofString())
        @Suppress("UNCHECKED_CAST") val parsed = try { Json.parse(response.body()) as? Map<String, Any?> } catch (e: Exception) { null }
        return response.statusCode() to parsed
    }
    fun setProfile(number: String, name: String = "Evdeki IPTV", user: String = S_USER, pass: String = S_PASS, url: String = "http://$S_HOST:8080") =
        call("POST", "/api/link/set", mapOf("deviceNumber" to formatNumber(number), "name" to name, "type" to "xtream", "url" to url, "username" to user, "password" to pass)).first
    fun clear(number: String) = call("POST", "/api/link/clear", mapOf("deviceNumber" to number)).first
    fun lookup(number: String) = call("POST", "/api/link/lookup", mapOf("deviceNumber" to number))
    private fun adminToken() = call("POST", "/api/admin/login", mapOf("key" to adminKey)).second!!["token"] as String
    fun adminList(): List<Map<String, Any?>> {
        @Suppress("UNCHECKED_CAST") return call("GET", "/api/admin/devices", bearer = adminToken()).second!!["devices"] as List<Map<String, Any?>>
    }
    fun adminDeleteAll() = adminList().forEach { call("DELETE", "/api/admin/devices/${it["id"]}", bearer = adminToken()) }
}

class MemStore(val number: String = randomDeviceNumber(ByteArray(6).also { SecureRandom().nextBytes(it) })) : DeviceStore {
    @Volatile var on = false
    override fun deviceNumber() = number
    override val stableNumber = true
    override fun isConnected() = on
    override fun setConnected(value: Boolean) { on = value }
}

/** LibraryStore.installCloudProfile / removeCloudProfile / detachCloudProfile ile aynı kurallar. */
class MemSink : ProfileSink {
    @Volatile var cur: LocalCloudProfile? = null
    @Volatile var data: CloudProfile? = null
    var nextId = 1L
    var removed = 0
    var detached = 0
    val installs = CopyOnWriteArrayList<Long>()
    override suspend fun current() = cur
    override suspend fun install(profile: CloudProfile): Long {
        val existing = cur
        val id = if (existing != null && existing.cloudId == profile.profileId) existing.id else nextId++
        cur = LocalCloudProfile(id, profile.profileId, profile.revision)
        data = profile
        installs.add(id)
        return id
    }
    override suspend fun remove() { cur = null; data = null; removed++ }
    override suspend fun detach() { cur = null; detached++ } // yerel profil olarak kalır (veri burada izlenmez)
}

fun expectKind(kind: CloudErrorKind, block: () -> Unit): CloudException? = try { block(); null } catch (e: CloudException) { if (e.kind == kind) e else null }

fun main(args: Array<String>) {
    val apiUrl = args[0]
    val adminKey = args[1]
    backendDir = File(args[2])
    val meta = DeviceMeta("Test TV", "android-tv", 7)
    val api = CloudApi(apiUrl, "LiLiPlayer-Test/1", allowInsecure = true)
    val site = Site(apiUrl, adminKey)
    val reset = "DELETE FROM tv_devices; DELETE FROM rate_limits;"

    // ============ A. CloudApi, gerçek sunucuya karşı ============
    println("--- A. CloudApi")
    sql(reset)
    val number = randomDeviceNumber(ByteArray(6).also { SecureRandom().nextBytes(it) })
    check("kayıt öncesi sync UNAUTHORIZED", expectKind(CloudErrorKind.UNAUTHORIZED) { api.sync(number) } != null)
    api.register(number, meta)
    check("kayıt sonrası sync assigned=false, profile=null", !api.sync(number).assigned && api.profile(number) == null)
    check("site numarayı buldu (cihaz adı), profil yok", site.lookup(number).let { it.first == 200 && it.second!!["deviceName"] == "Test TV" && it.second!!["profile"] == null })

    check("site profil gönderdi", site.setProfile(number) == 200)
    val sync1 = api.sync(number)
    check("sync: atanmış, revizyon 1", sync1.assigned && sync1.profileId.startsWith("prf_") && sync1.revision == 1L)
    val prof = api.profile(number)
    check("profil birebir geldi (Türkçe/emoji/tırnak/ters bölü dahil)",
        prof != null && prof.url == "http://$S_HOST:8080" && prof.username == S_USER && prof.password == S_PASS && prof.type == "xtream" && prof.name == "Evdeki IPTV" && prof.revision == 1L && prof.profileId == sync1.profileId)
    check("CloudProfile.toString gizli değer sızdırmıyor", prof != null && listOf(S_HOST, S_USER, S_PASS).none { prof.toString().contains(it) })
    check("site yeniden gönderince aynı profileId, revizyon 2", site.setProfile(number, name = "Yeni Ad") == 200 && api.sync(number).let { it.profileId == sync1.profileId && it.revision == 2L })

    val wrong = randomDeviceNumber(ByteArray(6) { 7 })
    val e401 = expectKind(CloudErrorKind.UNAUTHORIZED) { api.sync(wrong) }
    check("bilinmeyen numara -> UNAUTHORIZED", e401 != null && !e401.message.orEmpty().contains(wrong))
    check("başlık enjeksiyonu istemcide reddedilir", expectKind(CloudErrorKind.INVALID_RESPONSE) { api.sync("abc\r\nX-Evil: 1") } != null && expectKind(CloudErrorKind.INVALID_RESPONSE) { api.sync("AB CD") } != null)
    api.disconnect(number)
    check("disconnect: sunucu kaydı silindi", expectKind(CloudErrorKind.UNAUTHORIZED) { api.sync(number) } != null && site.lookup(number).first == 404)
    check("kapalı port -> NETWORK", expectKind(CloudErrorKind.NETWORK) { CloudApi("http://127.0.0.1:1", "t", allowInsecure = true, timeoutMs = 2000).sync("AAAAAAAAAAAA") } != null)
    check("https zorunlu", runCatching { CloudApi("http://example.test", "t") }.isFailure && runCatching { CloudApi("https://example.test", "t") }.isSuccess)

    // ---- sahte sunucu: kötü/beklenmedik cevaplar
    val hits = CopyOnWriteArrayList<String>()
    val other = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { ex -> hits.add(ex.requestHeaders.getFirst("Authorization").orEmpty()); ex.sendResponseHeaders(200, -1); ex.close() }; start()
    }
    val mock = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        fun reply(path: String, code: Int, body: String, type: String = "application/json", location: String? = null, sleep: Long = 0) = createContext(path) { ex ->
            if (sleep > 0) Thread.sleep(sleep)
            if (location != null) ex.responseHeaders.add("Location", location)
            ex.responseHeaders.add("Content-Type", type)
            val bytes = body.toByteArray()
            ex.sendResponseHeaders(code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) ex.responseBody.use { it.write(bytes) } else ex.close()
        }
        reply("/redirect/api/device/sync", 302, "", location = "http://127.0.0.1:${other.address.port}/steal")
        reply("/html/api/device/sync", 200, "<html>captive portal</html>", "text/html")
        reply("/array/api/device/sync", 200, "[1,2,3]")
        reply("/broken/api/device/sync", 200, "{\"assigned\":")
        reply("/missing/api/device/sync", 200, "{\"foo\":1}")
        reply("/wrongtype/api/device/sync", 200, "{\"assigned\":\"yes\"}")
        reply("/badrev/api/device/sync", 200, "{\"assigned\":true,\"profileId\":\"p\",\"revision\":\"3\"}")
        reply("/huge/api/device/sync", 200, "{\"assigned\":false,\"pad\":\"" + "x".repeat(70_000) + "\"}")
        reply("/s500/api/device/sync", 500, "{\"error\":{\"code\":\"internal_error\"}}")
        reply("/s503/api/device/sync", 503, "")
        reply("/s429/api/device/sync", 429, "{\"error\":{\"code\":\"rate_limited\"}}")
        reply("/s404/api/device/sync", 404, "{\"error\":{\"code\":\"not_found\"}}")
        reply("/s401/api/device/sync", 401, "{\"error\":{\"code\":\"unauthorized\"}}")
        reply("/slow/api/device/sync", 200, "{\"assigned\":false}", sleep = 1500)
        reply("/unassigned/api/device/profile", 200, "{\"assigned\":true}")
        start()
    }
    val mbase = "http://127.0.0.1:${mock.address.port}"
    fun mockApi(prefix: String, timeout: Int = 5000) = CloudApi("$mbase/$prefix", "t", allowInsecure = true, timeoutMs = timeout)
    val secretToken = "ABCDEF012345"
    check("yönlendirme izlenmez, Authorization başka adrese gitmez",
        expectKind(CloudErrorKind.INVALID_RESPONSE) { mockApi("redirect").sync(secretToken) } != null && hits.isEmpty())
    for ((prefix, name) in listOf("html" to "HTML cevap", "array" to "JSON dizi", "broken" to "bozuk JSON", "missing" to "eksik alan", "wrongtype" to "yanlış tür", "badrev" to "sayı yerine metin", "huge" to "64 KB üstü cevap")) {
        check("$name -> INVALID_RESPONSE", expectKind(CloudErrorKind.INVALID_RESPONSE) { mockApi(prefix).sync(secretToken) } != null)
    }
    check("500 -> SERVER", expectKind(CloudErrorKind.SERVER) { mockApi("s500").sync(secretToken) } != null)
    check("503 gövdesiz -> SERVER", expectKind(CloudErrorKind.SERVER) { mockApi("s503").sync(secretToken) } != null)
    check("429 -> RATE_LIMITED", expectKind(CloudErrorKind.RATE_LIMITED) { mockApi("s429").sync(secretToken) } != null)
    check("404 -> REJECTED", expectKind(CloudErrorKind.REJECTED) { mockApi("s404").sync(secretToken) } != null)
    check("401 gövdeli -> UNAUTHORIZED", expectKind(CloudErrorKind.UNAUTHORIZED) { mockApi("s401").sync(secretToken) } != null)
    check("zaman aşımı -> NETWORK", expectKind(CloudErrorKind.NETWORK) { mockApi("slow", 500).sync(secretToken) } != null)
    check("profil: assigned=true ama profil yok -> INVALID_RESPONSE", expectKind(CloudErrorKind.INVALID_RESPONSE) { mockApi("unassigned").profile(secretToken) } != null)
    mock.stop(0); other.stop(0)

    // ============ B. CloudManager (gerçek sunucu, bellekte depo/sink) ============
    println("--- B. CloudManager")
    sql(reset)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val store = MemStore()
    val sink = MemSink()
    val manager = CloudManager(api, store, sink, meta, scope)
    val installedEvents = CopyOnWriteArrayList<Long>()
    scope.launch { manager.installed.collect { installedEvents.add(it) } }
    fun settle() = runBlocking { delay(150) }

    runBlocking {
        check("başlangıç: Disconnected", manager.state.value == CloudState.Disconnected)
        manager.connect()
        val connected = withTimeout(15_000) { manager.state.first { it is CloudState.Connected } } as CloudState.Connected
        check("bağlandı: numara doğru, bağlı bayrağı yazıldı, profil yok", connected.number == store.number && store.on && sink.cur == null)
        check("sunucuda kayıtlı (site numarayı buluyor)", site.lookup(store.number).first == 200)

        check("site profil gönderdi", site.setProfile(store.number, name = "Birinci") == 200)
        manager.sync()
        val first = sink.cur
        check("profil yerel profile yazıldı (rev 1)", first?.revision == 1L && sink.data?.password == S_PASS && sink.data?.username == S_USER && sink.data?.name == "Birinci")
        settle()
        check("yeni profil için 'installed' olayı geldi", installedEvents.toList() == listOf(first!!.id))

        site.setProfile(store.number, name = "Birinci (yeni ad)")
        manager.sync(); settle()
        check("ad değişimi: aynı yerel satır güncellendi, olay yok", sink.cur?.id == first.id && sink.cur?.revision == 2L && sink.data?.name == "Birinci (yeni ad)" && installedEvents.size == 1)

        site.setProfile(store.number, name = "Birinci (yeni ad)", pass = S_PASS2, url = "https://yeni-$S_HOST")
        manager.sync()
        check("bilgi değişimi cihaza yansıdı (aynı satır, rev 3)", sink.cur?.id == first.id && sink.cur?.revision == 3L && sink.data?.password == S_PASS2 && sink.data?.url == "https://yeni-$S_HOST")

        manager.sync(); manager.sync()
        check("değişiklik yoksa tekrar yazma yok", sink.installs.size == 3)

        site.clear(store.number)
        manager.sync()
        check("site listeyi kaldırınca cihazdan da kalktı + bilgi mesajı", sink.cur == null && sink.removed == 1 && manager.notice.value.contains("kaldırıldı"))

        // eşzamanlı eşitleme: tek kurulum, tek olay
        site.setProfile(store.number, name = "Üçüncü")
        val before = sink.installs.size
        val evBefore = installedEvents.size
        val jobs = List(6) { launch(Dispatchers.Default) { manager.sync() } }
        jobs.forEach { it.join() }
        settle()
        check("6 eşzamanlı sync: tek kurulum, tek olay", sink.installs.size == before + 1 && installedEvents.size == evBefore + 1 && sink.cur != null)

        // otomatik eşitleme
        manager.startAutoSync(intervalMs = 300)
        manager.startAutoSync(intervalMs = 300)
        site.setProfile(store.number, name = "Üçüncü (otomatik)")
        val auto = runCatching { withTimeout(5000) { while (sink.data?.name != "Üçüncü (otomatik)") delay(100) } }.isSuccess
        check("otomatik eşitleme değişikliği kendisi aldı", auto)

        // yönetici cihazı sildi -> UNAUTHORIZED akışı
        val detachedBefore = sink.detached
        site.adminDeleteAll()
        val disc = runCatching { withTimeout(5000) { manager.state.first { it == CloudState.Disconnected } } }.isSuccess
        check("kayıt silinince Disconnected, bayrak kapandı, profil yerelde kaldı (detach)", disc && !store.on && sink.detached == detachedBefore + 1 && manager.notice.value.contains("kaldırılmış"))

        // yeniden bağlan: aynı numara
        manager.connect()
        withTimeout(15_000) { manager.state.first { it is CloudState.Connected } }
        check("yeniden bağlanma aynı numarayla çalıştı, eski liste gelmedi", site.lookup(store.number).let { it.first == 200 && it.second!!["profile"] == null } && site.adminList().size == 1)

        // elle bağlantı kesme: sunucu kaydı da silinir
        site.setProfile(store.number, name = "Dördüncü")
        manager.disconnect()
        check("disconnect: Disconnected, sunucu kaydı silindi, profil yerelde", !store.on && manager.state.value == CloudState.Disconnected && site.lookup(store.number).first == 404 && manager.notice.value.contains("yerel olarak kaldı") && !manager.notice.value.contains("silinemedi"))

        // bağlıyken Connect çağrısı yok sayılır
        sql("DELETE FROM rate_limits;")
        manager.connect()
        withTimeout(15_000) { manager.state.first { it is CloudState.Connected } }
        val devicesBefore = site.adminList().size
        manager.connect()
        check("zaten bağlıyken connect() yeni kayıt açmaz", site.adminList().size == devicesBefore)
    }

    // ============ C. Ağ hataları ============
    println("--- C. Ağ hataları")
    val deadApi = CloudApi("http://127.0.0.1:1", "t", allowInsecure = true, timeoutMs = 1500)
    val offManager = CloudManager(deadApi, MemStore(), MemSink(), meta, scope)
    runBlocking {
        offManager.connect()
        withTimeout(15_000) { offManager.state.first { it == CloudState.Disconnected } }
        check("sunucu yokken bağlanma anlaşılır hata veriyor, Disconnected kalıyor", offManager.notice.value.contains("ulaşılamadı"))

        val s2 = MemStore().apply { on = true }
        val k2 = MemSink().apply { cur = LocalCloudProfile(5, "prf_keep", 4) }
        val m2 = CloudManager(deadApi, s2, k2, meta, scope)
        check("bayrak varsa başlangıç durumu Connected", m2.state.value is CloudState.Connected)
        m2.sync()
        check("ağ kesilince Connected kalır, profil korunur, uyarı gösterilir",
            m2.state.value is CloudState.Connected && s2.on && k2.cur?.cloudId == "prf_keep" && k2.removed == 0 && k2.detached == 0 && m2.notice.value.contains("ulaşılamadı"))
        m2.disconnect()
        check("ağ yokken disconnect yerelde keser ve sunucu kaydı silinemedi diye söyler", !s2.on && m2.state.value == CloudState.Disconnected && m2.notice.value.contains("silinemedi") && k2.detached == 1)

        // Bağlı değilken açılışta "[Cloud]" işaretli yetim profil kalmasın.
        val k3 = MemSink().apply { cur = LocalCloudProfile(9, "prf_old", 1) }
        val m3 = CloudManager(deadApi, MemStore(), k3, meta, scope)
        m3.startAutoSync(intervalMs = 10_000)
        delay(300)
        check("bağlı değilken başlangıçta yetim bulut profili detach edilir", k3.detached == 1)
    }
    scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    println(if (failures == 0) "\nHEPSİ GEÇTİ" else "\n$failures BAŞARISIZ")
    System.exit(if (failures == 0) 0 else 1)
}
