package com.turkialawlqy.aman.link

import android.util.Base64
import android.util.Log
import com.turkialawlqy.aman.net.TweetNacl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

/**
 * إضافة من الجوال عبر QR — نفس طريقة تطبيق webOS بالضبط (وبنفس صفحة الجوال):
 *  1) التلفزيون يولّد مفتاحين (NaCl box) + قناة عشوائية.
 *  2) الـQR يفتح صفحة الإعداد على GitHub Pages، والمفتاح العام في جزء # من الرابط (ما يوصل لأي سيرفر).
 *  3) الجوال يشفّر البيانات ويرسلها لقناة ntfy.sh المجانية، والتلفزيون يفكها بمفتاحه.
 * mode: "yt" = رابط يوتيوب، "src" = اشتراك IPTV.
 */
class PhoneLink private constructor(
    val url: String,
    private val topic: String,
    private val secret: ByteArray,
    private val onReceive: (JsonObject) -> Boolean,
    private val onError: (String?) -> Unit,
) {
    companion object {
        /** صفحة الجوال (GitHub Pages لهذا المستودع: مجلد docs/setup) */
        const val SETUP_PAGE = "https://turkialawlqy.github.io/amankidz/setup/"
        private const val RELAY = "https://ntfy.sh"
        private const val TAG = "PhoneLink"

        private val http = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()

        fun b64url(b: ByteArray): String = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        fun fromB64url(s: String): ByteArray = Base64.decode(s, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

        /** يبدأ الاستقبال. onReceive ترجع true لو انحفظ (نرسل تأكيد للجوال). الجلسة تبقى لين stop(). */
        fun start(scope: CoroutineScope, mode: String, onReceive: (JsonObject) -> Boolean, onError: (String?) -> Unit): PhoneLink {
            val (pk, sk) = TweetNacl.boxKeyPair().let { it[0] to it[1] }
            val rnd = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val topic = "aman-" + b64url(rnd)
            val url = "$SETUP_PAGE#t=$topic&k=${b64url(pk)}&m=$mode"
            return PhoneLink(url, topic, sk, onReceive, onError).also { it.job = scope.launch(Dispatchers.IO) { it.loop() } }
        }
    }

    private var job: Job? = null
    private val seen = HashSet<String>()

    fun stop() { job?.cancel() }

    private suspend fun loop() {
        var since = "all"
        delay(1500)
        while (kotlin.coroutines.coroutineContext.isActive) {
            try {
                val req = Request.Builder().url("$RELAY/$topic/json?poll=1&since=$since").build()
                http.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    onError(null)
                    for (line in res.body.string().lineSequence()) {
                        if (line.isBlank()) continue
                        val msg = runCatching { Json.parseToJsonElement(line).jsonObject }.getOrNull() ?: continue
                        val id = msg["id"]?.jsonPrimitive?.content ?: continue
                        if (msg["event"]?.jsonPrimitive?.content != "message" || !seen.add(id)) continue
                        since = id
                        val body = msg["message"]?.jsonPrimitive?.content ?: continue
                        val data = open(body) ?: continue
                        val saved = runCatching { onReceive(data) }.getOrDefault(false)
                        if (saved) runCatching {
                            http.newCall(Request.Builder().url("$RELAY/$topic-ok").post("1".toRequestBody()).build()).execute().close()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "poll failed", e)
                onError("تعذر الاتصال بخدمة الإضافة — تأكد من الإنترنت")
            }
            delay(4000)
        }
    }

    /** يفك الرسالة: {"e": مفتاح الجوال المؤقت, "n": nonce, "c": النص المشفّر} */
    private fun open(envelope: String): JsonObject? = try {
        val env = Json.parseToJsonElement(envelope).jsonObject
        val plain = TweetNacl.boxOpen(
            fromB64url(env["c"]!!.jsonPrimitive.content),
            fromB64url(env["n"]!!.jsonPrimitive.content),
            fromB64url(env["e"]!!.jsonPrimitive.content),
            secret,
        )
        plain?.let { Json.parseToJsonElement(String(it, Charsets.UTF_8)).jsonObject }
    } catch (e: Exception) {
        null
    }
}
