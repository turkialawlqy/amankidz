package com.turkialawlqy.aman.yt

import android.util.Log
import com.turkialawlqy.aman.App
import com.turkialawlqy.aman.BuildConfig
import com.turkialawlqy.aman.net.NewPipeDownloader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File

/**
 * تحديث طريقة تشغيل يوتيوب بدون إصدار APK جديد.
 *
 * يوتيوب يغيّر مشغّله كل كم أسبوع، وكل تغيير كان يوقف الفيديوهات لين ننزّل نسخة جديدة. الحين:
 * 1) سكربت حل التحديات (yt-dlp/ejs) يتحدّث تلقائياً من آخر إصدار رسمي على GitHub.
 *    لو النسخة الجديدة ما اشتغلت، نرجع للنسخة المدمجة في التطبيق.
 * 2) قائمة عملاء يوتيوب (الاسم، الإصدار، نوع المشغّل…) تنقرأ من ملف `yt-clients.json`
 *    في مخزن releases على Supabase (نفس مكان ملفات التحديث). تعدّله من لوحة Supabase
 *    لما يغيّر yt-dlp قيمه، وكل الأجهزة تاخذه خلال ساعات. ما فيه ملف = القيم المدمجة.
 */
object YtRemoteConfig {
    private const val TAG = "YtRemoteConfig"
    private const val EJS_BASE = "https://github.com/yt-dlp/ejs/releases/latest/download/"
    private const val EVERY_MS = 12 * 60 * 60 * 1000L
    private const val MIN_GAP_MS = 30 * 60 * 1000L

    @Serializable
    data class RemoteClient(
        val key: String,
        val name: String,
        val version: String,
        val id: Int,
        val userAgent: String,
        val embedded: Boolean = false,
        val usesPoToken: Boolean = false,
        val stsV8: Boolean = false,
        val extraClient: Map<String, String> = emptyMap(),
    )

    @Serializable
    data class Config(
        val clients: List<RemoteClient> = emptyList(),
        val variantV5: String? = null,
        val variantV8: String? = null,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dir by lazy { File(App.instance.filesDir, "yt-remote").apply { mkdirs() } }
    private val prefs by lazy { App.instance.getSharedPreferences("yt_remote", 0) }

    @Volatile private var config: Config? = null
    @Volatile private var lastAttempt = 0L

    /** يبدأ من App.onCreate: يقرأ المحفوظ، ويحدّث كل 12 ساعة */
    fun init() {
        config = runCatching { json.decodeFromString<Config>(File(dir, "clients.json").readText()) }.getOrNull()
        scope.launch {
            while (true) {
                if (System.currentTimeMillis() - prefs.getLong("at", 0) >= EVERY_MS) refreshNow()
                delay(60 * 60 * 1000L)
            }
        }
    }

    /** لما يفشل كل شي في التشغيل: نجرب نجيب تحديث فوراً (مرة كل نص ساعة بالكثير) */
    fun refreshSoon() {
        if (System.currentTimeMillis() - lastAttempt < MIN_GAP_MS) return
        scope.launch { refreshNow() }
    }

    private fun refreshNow() {
        lastAttempt = System.currentTimeMillis()
        val solverChanged = runCatching { refreshSolver() }.onFailure { Log.w(TAG, "ejs update failed", it) }.getOrDefault(false)
        runCatching { refreshClients() }.onFailure { Log.w(TAG, "clients update failed", it) }
        prefs.edit().putLong("at", System.currentTimeMillis()).apply()
        if (solverChanged) JsChallengeSolver.reset()
    }

    // ------------------------------------------------------------------ سكربت حل التحديات

    /** سكربتات ejs المحمّلة (lib, core) — null = استخدم المدمجة */
    fun downloadedSolver(): Pair<String, String>? {
        if (prefs.getBoolean("ejs_bad", false)) return null
        val lib = File(dir, "yt.solver.lib.min.js")
        val core = File(dir, "yt.solver.core.min.js")
        if (!lib.exists() || !core.exists()) return null
        return runCatching { lib.readText() to core.readText() }.getOrNull()
    }

    /** النسخة المحمّلة ما اشتغلت → نرجع للمدمجة لين يطلع إصدار ثاني */
    fun markSolverBad() {
        if (!prefs.getBoolean("ejs_bad", false)) {
            Log.w(TAG, "downloaded ejs failed — using bundled copy")
            prefs.edit().putBoolean("ejs_bad", true).apply()
        }
    }

    private fun refreshSolver(): Boolean {
        val lib = fetch(EJS_BASE + "yt.solver.lib.min.js")
        val core = fetch(EJS_BASE + "yt.solver.core.min.js")
        val valid = lib.length > 10_000 && core.length > 2_000 &&
            lib.contains("yt-dlp/ejs") && core.contains("yt-dlp/ejs") &&
            lib.contains("var lib") && core.contains("var jsc")
        if (!valid) error("unexpected ejs files")
        val hash = (lib + core).hashCode().toString()
        if (hash == prefs.getString("ejs_hash", null)) return false
        File(dir, "yt.solver.lib.min.js").writeText(lib)
        File(dir, "yt.solver.core.min.js").writeText(core)
        prefs.edit().putString("ejs_hash", hash).putBoolean("ejs_bad", false).apply()
        Log.i(TAG, "ejs updated")
        return true
    }

    // ------------------------------------------------------------------ عملاء يوتيوب

    fun clients(): List<RemoteClient>? = config?.clients?.takeIf { it.isNotEmpty() }
    fun variantV5(): String? = config?.variantV5
    fun variantV8(): String? = config?.variantV8

    private fun refreshClients() {
        if (BuildConfig.SUPABASE_URL.isBlank()) return
        val url = BuildConfig.SUPABASE_URL.trimEnd('/') + "/storage/v1/object/public/releases/yt-clients.json"
        val req = Request.Builder().url(url).build()
        NewPipeDownloader.client.newCall(req).execute().use { resp ->
            if (resp.code == 404 || resp.code == 400) { // ما فيه ملف → القيم المدمجة
                File(dir, "clients.json").delete(); config = null; return
            }
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val text = resp.body.string()
            val parsed = json.decodeFromString<Config>(text)
            File(dir, "clients.json").writeText(text)
            config = parsed
        }
    }

    private fun fetch(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", NewPipeDownloader.USER_AGENT).build()
        NewPipeDownloader.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} for $url")
            return resp.body.string()
        }
    }
}
