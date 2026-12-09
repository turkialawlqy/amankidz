package com.turkialawlqy.aman.link

import android.content.Context
import com.turkialawlqy.aman.data.ContentItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import com.turkialawlqy.aman.yt.bestUrl

/**
 * تبويب "يوتيوب": فيديوهات وقنوات وقوائم تشغيل تنضاف من الجوال (QR) وتنحفظ على التلفزيون نفسه.
 * المعرّف يبدأ بـ "yl:" — المشغّل يسمح فيها (ولي الأمر هو اللي أضافها بعد رمز الإعدادات).
 */
object YtLocal {
    @Serializable
    data class Entry(
        val id: String,
        val kind: String, // video | channel | playlist
        val url: String,
        val title: String,
        val thumb: String? = null,
        val addedAt: Long = System.currentTimeMillis(),
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var prefs: android.content.SharedPreferences? = null
    private val _items = MutableStateFlow<List<Entry>>(emptyList())
    val items: StateFlow<List<Entry>> = _items.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("yt_local", Context.MODE_PRIVATE)
        _items.value = runCatching {
            json.decodeFromString(ListSerializer(Entry.serializer()), prefs?.getString("items", null) ?: "[]")
        }.getOrDefault(emptyList())
    }

    private fun save(list: List<Entry>) {
        _items.value = list
        prefs?.edit()?.putString("items", json.encodeToString(ListSerializer(Entry.serializer()), list))?.apply()
    }

    fun isLocalId(id: String?) = id?.startsWith("yl:") == true

    /** نوع الرابط: فيديو / قناة / قائمة — null لو مو رابط يوتيوب */
    fun kindOf(url: String): String? {
        val u = url.trim()
        if (!Regex("^https?://([\\w-]+\\.)?(youtube\\.com|youtu\\.be|youtube-nocookie\\.com)/", RegexOption.IGNORE_CASE).containsMatchIn(u)) return null
        return when {
            Regex("[?&]v=[\\w-]{11}").containsMatchIn(u) || Regex("youtu\\.be/[\\w-]{11}").containsMatchIn(u) ||
                Regex("/(shorts|live|embed)/[\\w-]{11}").containsMatchIn(u) -> "video"
            Regex("[?&]list=[\\w-]+").containsMatchIn(u) -> "playlist"
            Regex("/(@[^/?#]+|channel/[\\w-]+|c/[^/?#]+|user/[^/?#]+)").containsMatchIn(u) -> "channel"
            else -> null
        }
    }

    private fun idFor(kind: String, url: String): String {
        val key = when (kind) {
            "video" -> com.turkialawlqy.aman.yt.VideoExtractor.videoIdOf(url) ?: url
            "playlist" -> Regex("[?&]list=([\\w-]+)").find(url)?.groupValues?.get(1) ?: url
            else -> Regex("/(@[^/?#]+|channel/[\\w-]+|c/[^/?#]+|user/[^/?#]+)").find(url)?.groupValues?.get(1) ?: url
        }
        return "yl:$kind:$key"
    }

    /** يضيف رابط (من الجوال). يرجع الإدخال أو null لو الرابط مو يوتيوب */
    fun add(url: String, title: String?): Entry? {
        val clean = url.trim()
        val kind = kindOf(clean) ?: return null
        // قائمة تشغيل داخل رابط فيديو (watch?v=…&list=…) = فيديو. لو بغاها قائمة يرسل رابط القائمة
        val id = idFor(kind, clean)
        val vid = if (kind == "video") com.turkialawlqy.aman.yt.VideoExtractor.videoIdOf(clean) else null
        val e = Entry(
            id = id, kind = kind, url = clean,
            title = title?.trim()?.takeIf { it.isNotEmpty() } ?: when (kind) { "video" -> "فيديو"; "playlist" -> "قائمة تشغيل"; else -> "قناة" },
            thumb = vid?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" },
        )
        save(listOf(e) + _items.value.filterNot { it.id == id })
        // الاسم والصورة من يوتيوب (بالخلفية)
        scope.launch { fillMeta(e, keepTitle = !title.isNullOrBlank()) }
        return e
    }

    fun remove(id: String) = save(_items.value.filterNot { it.id == id })

    private fun fillMeta(e: Entry, keepTitle: Boolean) {
        val yt = ServiceList.YouTube
        val (name, thumb) = runCatching {
            when (e.kind) {
                "channel" -> ChannelInfo.getInfo(yt, e.url).let { it.name to it.avatars.bestUrl() }
                "playlist" -> PlaylistInfo.getInfo(yt, e.url).let { it.name to it.thumbnails.bestUrl() }
                else -> StreamInfo.getInfo(yt, e.url).let { it.name to (e.thumb ?: it.thumbnails.bestUrl()) }
            }
        }.getOrNull() ?: return
        save(_items.value.map {
            if (it.id != e.id) it else it.copy(title = if (keepTitle || name.isNullOrBlank()) it.title else name, thumb = thumb ?: it.thumb)
        })
    }

    /** كـ ContentItem عشان صفحة القناة/القائمة والمشغّل يشتغلون عليه بدون تغيير */
    fun Entry.toItem(): ContentItem = ContentItem(
        id = id, deviceId = "", kind = kind,
        youtubeId = if (kind == "video") com.turkialawlqy.aman.yt.VideoExtractor.videoIdOf(url) ?: "" else "",
        url = url, title = title, thumbnailUrl = thumb, offline = false,
    )
}
