package com.turkialawlqy.aman.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Calendar

/**
 * التطبيق المستقل (مثل نسخة webOS): بدون لوحة أهل ولا سيرفر.
 * الاشتراكات + رمز ولي الأمر + حد المشاهدة + المذاكرة والنوم — كلها محفوظة في هذا التلفزيون.
 */
object LocalStore {
    /** مستقل = ما نتصل بلوحة الأهل أبداً */
    const val ENABLED = true

    @Serializable
    data class Settings(
        /** تجزئة الرمز (v1:salt:hash) — الرمز نفسه ما ينحفظ */
        val pin: String? = null,
        val dailyLimitMin: Int? = null,
        val studyEnabled: Boolean = false,
        val studyStartHour: Int = 16,
        val studyEndHour: Int = 18,
        val bedtimeEnabled: Boolean = false,
        val bedtimeHour: Int = 21,
        val wakeHour: Int = 6,
        val autoDownload: Boolean = false,
        val saveWatched: Boolean = false,
        val downloadQuality: Int = 720,
        val audioLang: String = "ar",
        val theme: String = "cinema",
        val bonusMinutes: Int = 0,
        val bonusDay: String? = null,
        val sleepAt: String? = null,
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var prefs: SharedPreferences

    private val _sources = MutableStateFlow<List<IptvSource>>(emptyList())
    val sources: StateFlow<List<IptvSource>> = _sources.asStateFlow()
    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("aman_local", Context.MODE_PRIVATE)
        _sources.value = runCatching {
            json.decodeFromString(ListSerializer(IptvSource.serializer()), prefs.getString("sources", null) ?: "[]")
        }.getOrDefault(emptyList())
        _settings.value = runCatching { json.decodeFromString(Settings.serializer(), prefs.getString("settings", null) ?: "{}") }
            .getOrDefault(Settings())
    }

    // ------------------------------------------------------------------ الحالة اللي تشوفها الشاشات

    /** "جهاز" محلي يلبّي الشاشات اللي كانت تعتمد على لوحة الأهل */
    fun device(): Device {
        val s = _settings.value
        return Device(
            id = "local", parentId = "local", name = "التلفزيون",
            saveWatched = s.saveWatched, autoDownload = s.autoDownload, downloadQuality = s.downloadQuality,
            hasPinRaw = s.pin, dailyLimitMin = s.dailyLimitMin,
            bonusMinutes = s.bonusMinutes, bonusDay = s.bonusDay, sleepAt = s.sleepAt,
            weekendDays = emptyList(), theme = s.theme, searchEnabled = true,
        )
    }

    fun ready(): TvState.Ready = TvState.Ready(device(), items = emptyList(), iptv = _sources.value)

    fun updateSettings(f: (Settings) -> Settings) {
        val n = f(_settings.value)
        _settings.value = n
        prefs.edit().putString("settings", json.encodeToString(Settings.serializer(), n)).apply()
    }

    // ------------------------------------------------------------------ الاشتراكات

    private fun saveSources(list: List<IptvSource>) {
        _sources.value = list
        prefs.edit().putString("sources", json.encodeToString(ListSerializer(IptvSource.serializer()), list)).apply()
    }

    data class Input(val name: String, val url: String, val username: String, val password: String)

    /** رابط M3U (get.php?username=..&password=..) أو رابط السيرفر + المستخدم والكلمة */
    fun normalize(name: String?, url: String?, username: String?, password: String?): Input? {
        var u = url?.trim().orEmpty()
        var user = username?.trim().orEmpty()
        var pass = password?.trim().orEmpty()
        if (u.isEmpty()) return null
        if (!Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(u)) u = "http://$u"
        val parsed = runCatching { java.net.URI(u) }.getOrNull() ?: return null
        val host = parsed.host ?: return null
        val q = parsed.rawQuery.orEmpty().split('&').mapNotNull {
            val i = it.indexOf('='); if (i <= 0) null else it.substring(0, i) to java.net.URLDecoder.decode(it.substring(i + 1), "UTF-8")
        }.toMap()
        if (user.isEmpty()) user = q["username"].orEmpty()
        if (pass.isEmpty()) pass = q["password"].orEmpty()
        if (user.isEmpty() || pass.isEmpty()) return null
        val port = if (parsed.port > 0) ":${parsed.port}" else ""
        return Input(name?.trim().orEmpty(), "${parsed.scheme}://$host$port", user, pass)
    }

    fun addSource(name: String?, url: String?, username: String?, password: String?): IptvSource? {
        val n = normalize(name, url, username, password) ?: return null
        val list = _sources.value.toMutableList()
        val i = list.indexOfFirst { it.url == n.url && it.username == n.username }
        if (i >= 0) { // نفس السيرفر ونفس المستخدم = تحديث
            val e = list[i].copy(password = n.password, name = n.name.ifBlank { list[i].name })
            list[i] = e; saveSources(list); return e
        }
        val host = runCatching { java.net.URI(n.url).host }.getOrNull() ?: n.url
        val src = IptvSource(
            id = java.util.UUID.randomUUID().toString(), // UUID: باقي الكود يعتمد على أول 6 حروف hex
            kind = "xtream", name = n.name.ifBlank { "اشتراك ${list.size + 1} ($host)" },
            url = n.url, username = n.username, password = n.password,
        )
        saveSources(list + src)
        return src
    }

    /** بيانات وصلت من الجوال: {name,url,username,password} */
    fun addFromPhone(o: JsonObject): IptvSource? {
        fun s(k: String) = (o[k] as? JsonPrimitive)?.content
        return addSource(s("name"), s("url"), s("username"), s("password"))
    }

    fun removeSource(id: String) = saveSources(_sources.value.filter { it.id != id })

    fun makePrimary(id: String) {
        val list = _sources.value.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        if (i <= 0) return
        list.add(0, list.removeAt(i)); saveSources(list)
    }

    /** اختبار سريع: (نشط؟، الرسالة) */
    suspend fun testSource(url: String, username: String, password: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val q = "username=${java.net.URLEncoder.encode(username, "UTF-8")}&password=${java.net.URLEncoder.encode(password, "UTF-8")}"
            val req = okhttp3.Request.Builder().url("${url.trimEnd('/')}/player_api.php?$q").build()
            okhttp3.OkHttpClient.Builder().callTimeout(java.time.Duration.ofSeconds(15)).build().newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@withContext false to "السيرفر رد ${r.code}"
                val j = runCatching { Json.parseToJsonElement(r.body.string()) as JsonObject }.getOrNull()
                val info = j?.get("user_info") as? JsonObject
                val auth = (info?.get("auth") as? JsonPrimitive)?.intOrNull
                if (info == null || auth == 0) return@withContext false to "اسم المستخدم أو كلمة المرور غير صحيحة"
                fun s(k: String) = (info[k] as? JsonPrimitive)?.content
                val status = s("status")
                val exp = s("exp_date")?.toLongOrNull()?.let {
                    java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale("ar")).format(java.util.Date(it * 1000))
                } ?: "غير محدد"
                (status == "Active") to "الحالة: ${if (status == "Active") "نشط" else status} · ينتهي: $exp · الاتصالات: ${s("active_cons") ?: 0}/${s("max_connections") ?: "?"}"
            }
        } catch (e: Exception) {
            false to "تعذر الوصول للسيرفر — تأكد من الرابط والإنترنت"
        }
    }

    // ------------------------------------------------------------------ رمز ولي الأمر

    private const val FREE_TRIES = 5
    private const val BASE_LOCK_SEC = 60
    private const val MAX_LOCK_SEC = 3600

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun digest(salt: String, pin: String): String =
        hex(MessageDigest.getInstance("SHA-512").digest("aman-pin:$salt:$pin".toByteArray())).take(64)

    fun hasPin(): Boolean = !_settings.value.pin.isNullOrBlank()

    fun setPin(pin: String?) {
        val salt = hex(ByteArray(8).also { SecureRandom().nextBytes(it) })
        updateSettings { it.copy(pin = pin?.let { p -> "v1:$salt:${digest(salt, p)}" }) }
        prefs.edit().remove("pin_fails").remove("pin_until").apply()
    }

    /** رموز سهلة التخمين (0000، 1234، 1212، سنوات…) */
    fun isWeakPin(pin: String): Boolean {
        if (!Regex("^\\d{4}$").matches(pin)) return true
        if (Regex("^(\\d)\\1{3}$").matches(pin)) return true
        if ("01234567890".contains(pin) || "09876543210".contains(pin)) return true
        if (Regex("^(\\d\\d)\\1$").matches(pin)) return true
        if (Regex("^(19|20)\\d\\d$").matches(pin)) return true
        return false
    }

    /** الثواني الباقية على القفل المؤقت بعد محاولات خاطئة كثيرة */
    fun pinLockRemaining(now: Long = System.currentTimeMillis()): Int {
        val until = prefs.getLong("pin_until", 0)
        return if (until > now) ((until - now + 999) / 1000).toInt() else 0
    }

    fun checkPin(pin: String, now: Long = System.currentTimeMillis()): Boolean {
        val stored = _settings.value.pin ?: return true
        if (pinLockRemaining(now) > 0) return false
        val parts = stored.split(':')
        val ok = parts.size == 3 && parts[0] == "v1" &&
            MessageDigest.isEqual(digest(parts[1], pin).toByteArray(), parts[2].toByteArray())
        if (ok) { prefs.edit().remove("pin_fails").remove("pin_until").apply(); return true }
        val fails = prefs.getInt("pin_fails", 0) + 1
        var until = 0L
        if (fails >= FREE_TRIES && fails % FREE_TRIES == 0) {
            val round = fails / FREE_TRIES - 1
            until = now + minOf(MAX_LOCK_SEC.toLong(), BASE_LOCK_SEC.toLong() shl round.coerceAtMost(10)) * 1000
        }
        prefs.edit().putInt("pin_fails", fails).putLong("pin_until", until).apply()
        return false
    }

    // ------------------------------------------------------------------ المذاكرة والنوم

    /** "4 م" / "6 ص" */
    fun formatHour(h: Int): String = "${if (h % 12 == 0) 12 else h % 12} ${if (h < 12) "ص" else "م"}"

    /** (العنوان، الرسالة) لو التشغيل مقفل الحين بسبب النوم أو المذاكرة */
    fun routineBlock(now: Long = System.currentTimeMillis()): Pair<String, String>? {
        if (!ENABLED || !::prefs.isInitialized) return null
        val s = _settings.value
        val c = Calendar.getInstance().apply { timeInMillis = now }
        val m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        fun inside(a: Int, b: Int): Boolean { if (a == b) return false; return if (a < b) m in a until b else m >= a || m < b }
        if (s.bedtimeEnabled && inside(s.bedtimeHour * 60, s.wakeHour * 60))
            return "🛌  وقت النوم" to "حان وقت النوم والراحة لأحلام سعيدة! نكمل الساعة ${formatHour(s.wakeHour)} 🌙⭐"
        if (s.studyEnabled && inside(s.studyStartHour * 60, s.studyEndHour * 60))
            return "🎒  وقت المذاكرة" to "وقت المذاكرة والواجبات المدرسية يا بطل! نكمل الساعة ${formatHour(s.studyEndHour)} 📚✏️"
        return null
    }

    /** يمسح الاشتراكات والإعدادات (إعادة ضبط) */
    fun factoryReset() {
        prefs.edit().clear().apply()
        _sources.value = emptyList()
        _settings.value = Settings()
    }
}
