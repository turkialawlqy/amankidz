@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.turkialawlqy.aman.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turkialawlqy.aman.data.ChildProfile
import com.turkialawlqy.aman.data.ContentItem
import com.turkialawlqy.aman.link.PhoneLink
import com.turkialawlqy.aman.link.YtLocal
import com.turkialawlqy.aman.link.YtLocal.toItem
import com.turkialawlqy.aman.player.ResumeStore
import com.turkialawlqy.aman.player.VideoMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * واجهة "سينما" مطابقة لتطبيق webOS (نفس الشريط والتبويبات والصفحات):
 * الرئيسية، التالي، مباشر، أفلام، مسلسلات، مكتبتي، مباريات، يوتيوب + البحث.
 */

private val AtvBg = Color(0xFF0B0B0D)
private val AtvDim = Color(0xFFA1A1A6)
private val AtvInk = Color(0xFF0B0B0D)

internal data class AtvTab(val key: String, val label: String, val badge: Int? = null, val onClick: () -> Unit)

// ------------------------------------------------------------------ الشريط العلوي العائم

/**
 * يمين: الملف الشخصي — الوسط: كبسولة التبويبات الزجاجية + البحث — يسار: سنجوب + الإعدادات + الساعة.
 * solid = خلفية غامقة متدرّجة (لما ننزل أو في غير الرئيسية)
 */
@Composable
internal fun AtvHeader(
    tabs: List<AtvTab>,
    current: String,
    searchKey: String,
    onSearch: (() -> Unit)?,
    solid: Boolean,
    profile: ChildProfile?,
    onProfile: (() -> Unit)?,
    onSanjoob: () -> Unit,
    onSettings: () -> Unit,
    remainingLabel: String?,
) {
    Box(
        Modifier.fillMaxWidth().height(96.dp)
            .then(if (solid) Modifier.background(Brush.verticalGradient(
                0f to AtvBg.copy(alpha = 0.97f), 0.65f to AtvBg.copy(alpha = 0.88f), 1f to Color.Transparent)) else Modifier)
            .padding(horizontal = 48.dp),
    ) {
        // يمين: الملف
        Row(Modifier.align(Alignment.CenterStart).width(256.dp), verticalAlignment = Alignment.CenterVertically) {
            AtvIconButton(48.dp, onClick = onProfile ?: {}) { focused ->
                Text(profile?.avatar ?: "🧒", fontSize = 24.sp)
            }
            if (profile != null) {
                Spacer(Modifier.width(12.dp))
                Text(profile.name, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        // الوسط: التبويبات
        LazyRow(
            Modifier.align(Alignment.Center).widthIn(max = 900.dp).focusRestorer()
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.10f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(tabs, key = { _, t -> t.key }) { _, t ->
                AtvTabButton(t.label + (t.badge?.takeIf { it > 0 }?.let { "  $it" } ?: ""), t.key == current, t.onClick)
            }
            if (onSearch != null) item("search") {
                AtvIconButton(40.dp, selected = current == searchKey, onClick = onSearch, tab = true) { f ->
                    NavIcon("search", if (f) AtvInk else Color.White.copy(alpha = 0.85f), 18.dp)
                }
            }
        }
        // يسار: سنجوب + الإعدادات + الساعة
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (remainingLabel != null) InfoChip(remainingLabel, fontSize = 13)
            AtvIconButton(44.dp, onClick = onSanjoob) { Text("🐿️", fontSize = 20.sp) }
            AtvIconButton(44.dp, onClick = onSettings) { f -> NavIcon("settings", if (f) AtvInk else Color.White.copy(alpha = 0.85f), 20.dp) }
            AtvClock()
        }
    }
}

@Composable
private fun AtvTabButton(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    val bg by animateColorAsState(
        when { focused -> Color.White; selected -> Color.White.copy(alpha = 0.16f); else -> Color.Transparent }, label = "atvTab",
    )
    Box(
        Modifier.tvLift(focused, shape, scaleTo = 1.08f)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape).background(bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(label, color = when { focused -> AtvInk; selected -> Color.White; else -> Color.White.copy(alpha = 0.72f) },
            fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** زر دائري زجاجي (الملف، سنجوب، الإعدادات، البحث) — يتحدد أبيض ويكبر */
@Composable
internal fun AtvIconButton(
    size: Dp,
    selected: Boolean = false,
    tab: Boolean = false,
    onClick: () -> Unit,
    content: @Composable (focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier.size(size).tvLift(focused, CircleShape, scaleTo = 1.12f)
            .onFocusChanged { focused = it.isFocused }
            .clip(CircleShape)
            .background(when {
                focused -> Color.White
                selected -> Color.White.copy(alpha = 0.16f)
                tab -> Color.Transparent
                else -> Color.White.copy(alpha = 0.08f)
            })
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content(focused) }
}

@Composable
private fun AtvClock() {
    val fmt = remember { java.text.SimpleDateFormat("hh:mm a", java.util.Locale("ar")) }
    val time by produceState(fmt.format(java.util.Date())) {
        while (true) { kotlinx.coroutines.delay(30_000); value = fmt.format(java.util.Date()) }
    }
    Text(time, color = Color.White.copy(alpha = 0.85f), fontSize = 17.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 8.dp))
}

// ------------------------------------------------------------------ عناصر مشتركة

@Composable
internal fun AtvEmptyState(icon: String, title: String, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().height(420.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Text(icon, fontSize = 60.sp)
        Spacer(Modifier.height(12.dp))
        Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(text, color = AtvDim, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 480.dp))
        if (action != null) { Spacer(Modifier.height(22.dp)); action() }
    }
}

@Composable
internal fun AtvPageTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, modifier = modifier)
}

/** مفتاح بين خيارات (الكل / مسلسلات / أفلام) — كبسولة زجاجية */
@Composable
internal fun AtvSegment(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.10f)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) { options.forEach { (k, label) -> AtvTabButton(label, k == selected) { onSelect(k) } } }
}

/** بطاقة "التالي" العرضية 16:9 مع شريط التقدم والدقائق المتبقية */
@Composable
internal fun UpNextCard(meta: VideoMeta, thumb: String?, progress: Float?, sub: String, width: Dp?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .onFocusChanged { focused = it.isFocused; if (it.isFocused && thumb != null) Ambient.image = thumb }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).tvLift(focused, shape, 1.1f).clip(shape).background(Color(0xFF1C1C1E))) {
            if (thumb != null) coil3.compose.AsyncImage(model = thumb, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize())
            else Text("🎬", fontSize = 44.sp, modifier = Modifier.align(Alignment.Center))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f)), contentAlignment = Alignment.Center) {
                    Text("▶", color = Color.Black, fontSize = 13.sp)
                }
                Spacer(Modifier.width(12.dp))
                val p = (progress ?: 0f).coerceIn(0.04f, 1f)
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.25f))) {
                    Box(Modifier.fillMaxWidth(p).fillMaxHeight().background(Color.White))
                }
            }
            FocusSheen(focused)
        }
        Column(Modifier.padding(top = if (focused) 20.dp else 12.dp)) {
            Text(meta.title, color = if (focused) Color.White else Color.White.copy(alpha = 0.62f), fontSize = 15.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Color.White.copy(alpha = 0.4f), fontSize = 12.sp, maxLines = 1)
        }
    }
}

// ------------------------------------------------------------------ التالي

/** صفحة "التالي": كل اللي بدأ يشوفه، مع فلتر الكل / مسلسلات / أفلام */
@Composable
internal fun ContinuePage(
    modifier: Modifier,
    items: List<ContentItem>,
    firstFocus: FocusRequester,
    thumbOf: (VideoMeta) -> String?,
    onPlay: (List<VideoMeta>, Int) -> Unit,
) {
    val all by ResumeStore.continueWatching.collectAsState()
    val progress by ResumeStore.progress.collectAsState()
    var filter by remember { mutableStateOf("all") }
    fun isSeries(m: VideoMeta) = m.sourceId?.startsWith("xs:") == true ||
        items.firstOrNull { it.youtubeId == m.videoId }?.parentId != null ||
        items.firstOrNull { it.id == m.sourceId }?.kind.let { it == "mix" || it == "playlist" || it == "channel" }
    val series = all.filter { isSeries(it) }
    val movies = all.filterNot { isSeries(it) }
    val list = when (filter) { "series" -> series; "movies" -> movies; else -> all }
    Column(modifier.padding(horizontal = 64.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            AtvPageTitle("التالي", Modifier.focusRequester(firstFocus).clickable { })
            Spacer(Modifier.weight(1f))
            AtvSegment(listOf("all" to "الكل ${all.size}", "series" to "مسلسلات ${series.size}", "movies" to "أفلام ${movies.size}"),
                filter, { filter = it })
        }
        if (list.isEmpty()) AtvEmptyState("🍿", "لا شيء هنا بعد", "ابدأ مشاهدة أي حلقة أو فيلم وسيظهر هنا لتكمل من حيث وقفت.")
        else LazyVerticalGrid(
            GridCells.Fixed(4), Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(list, key = { _, m -> m.videoId }) { i, m ->
                UpNextCard(m, thumbOf(m), progress[m.videoId], if (isSeries(m)) "مسلسل" else "فيلم", null) { onPlay(list, i) }
            }
        }
    }
}

// ------------------------------------------------------------------ المباريات

private data class Match(val league: String, val home: String, val away: String, val homeBadge: String?, val awayBadge: String?, val at: Long?)

private suspend fun upcomingMatches(limit: Int = 20): List<Match> = withContext(Dispatchers.IO) {
    val leagues = listOf("4328" to "الدوري الإنجليزي الممتاز", "4335" to "الدوري الإسباني")
    val http = okhttp3.OkHttpClient()
    leagues.flatMap { (id, name) ->
        runCatching {
            val body = http.newCall(okhttp3.Request.Builder().url("https://www.thesportsdb.com/api/v1/json/123/eventsnextleague.php?id=$id").build())
                .execute().use { it.body.string() }
            val events = kotlinx.serialization.json.Json.parseToJsonElement(body)
                .let { (it as kotlinx.serialization.json.JsonObject)["events"] as? kotlinx.serialization.json.JsonArray }.orEmpty()
            events.map { e ->
                val o = e as kotlinx.serialization.json.JsonObject
                fun s(k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
                Match(name, s("strHomeTeam") ?: "", s("strAwayTeam") ?: "", s("strHomeTeamBadge"), s("strAwayTeamBadge"),
                    s("strTimestamp")?.let { ts -> runCatching {
                        java.time.LocalDateTime.parse(ts.removeSuffix("Z").substringBefore("+")).atZone(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
                    }.getOrNull() })
            }
        }.getOrDefault(emptyList())
    }.sortedBy { it.at ?: Long.MAX_VALUE }.take(limit)
}

@Composable
internal fun MatchesPage(modifier: Modifier, firstFocus: FocusRequester) {
    val matches by produceState<List<Match>?>(null) { value = upcomingMatches() }
    val fmt = remember { java.text.SimpleDateFormat("dd/MM  hh:mm a", java.util.Locale("ar")) }
    LazyColumn(modifier.padding(horizontal = 64.dp), contentPadding = PaddingValues(bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item("t") {
            Column(Modifier.padding(top = 8.dp, bottom = 14.dp)) {
                AtvPageTitle("المباريات", Modifier.focusRequester(firstFocus).clickable { })
                Text("مواعيد المباريات القادمة لأشهر الدوريات", color = AtvDim, fontSize = 14.sp)
            }
        }
        val list = matches
        when {
            list == null -> item("l") { AtvEmptyState("⏳", "جاري جلب المواعيد…", "") }
            list.isEmpty() -> item("e") { AtvEmptyState("⚽", "لا توجد مباريات قادمة حالياً", "حاول مرة أخرى لاحقاً") }
            else -> itemsIndexed(list, key = { i, m -> "$i${m.home}${m.away}" }) { _, m -> MatchRow(m, fmt) }
        }
    }
}

@Composable
private fun MatchRow(m: Match, fmt: java.text.SimpleDateFormat) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val ink = if (focused) AtvInk else Color.White
    Row(
        Modifier.widthIn(max = 900.dp).fillMaxWidth().tvLift(focused, shape, 1.03f)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape).background(if (focused) Color.White else Color(0xFF1C1C1E))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(m.home, color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (m.homeBadge != null) { Spacer(Modifier.width(8.dp)); coil3.compose.AsyncImage(m.homeBadge, null, Modifier.size(32.dp)) }
        }
        Column(Modifier.padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(m.league, color = if (focused) AtvInk.copy(alpha = 0.6f) else AtvDim, fontSize = 12.sp)
            Text(m.at?.let { fmt.format(java.util.Date(it)) } ?: "--", color = ink, fontSize = 15.sp, fontWeight = FontWeight.Black,
                style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr))
        }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (m.awayBadge != null) { coil3.compose.AsyncImage(m.awayBadge, null, Modifier.size(32.dp)); Spacer(Modifier.width(8.dp)) }
            Text(m.away, color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

// ------------------------------------------------------------------ يوتيوب

/**
 * تبويب يوتيوب: اللي انضاف من الجوال (فيديوهات، قنوات، قوائم) + محتوى لوحة الأهل.
 * زر "إضافة من الجوال" يفتح رمز QR (بعد رمز ولي الأمر لو موجود).
 */
@Composable
internal fun YouTubePage(
    modifier: Modifier,
    firstFocus: FocusRequester,
    onAdd: () -> Unit,
    onOpen: (ContentItem) -> Unit,
    panel: (@Composable () -> Unit)?,
) {
    val context = LocalContext.current
    val local by YtLocal.items.collectAsState()
    val videos = local.filter { it.kind == "video" }
    val channels = local.filter { it.kind == "channel" }
    val playlists = local.filter { it.kind == "playlist" }
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 48.dp)) {
        item("t") {
            Row(Modifier.fillMaxWidth().padding(start = 64.dp, end = 64.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AtvPageTitle("يوتيوب")
                Spacer(Modifier.weight(1f))
                FocusButton("＋  إضافة من الجوال", onAdd, Modifier.focusRequester(firstFocus), fontSize = 16, primary = true)
            }
        }
        if (local.isEmpty() && panel == null) item("e") {
            AtvEmptyState("▶️", "ما فيه شي بعد", "اضغط «إضافة من الجوال» وامسح الرمز، وأرسل رابط فيديو أو قناة أو قائمة تشغيل من يوتيوب.")
        }
        if (videos.isNotEmpty()) item("v") {
            AtvShelf("فيديوهات") {
                itemsIndexed(videos, key = { _, e -> e.id }) { i, e ->
                    FocusTile(e.title, e.thumb, 300.dp, onClick = {
                        com.turkialawlqy.aman.player.PlayerActivity.start(context, videos.map { it.url }, i, itemIds = videos.map { it.id })
                    })
                }
            }
        }
        if (channels.isNotEmpty()) item("c") {
            AtvShelf("قنوات") {
                itemsIndexed(channels, key = { _, e -> e.id }) { _, e ->
                    FocusTile(e.title, e.thumb, 150.dp, circle = true, onClick = { onOpen(e.toItem()) })
                }
            }
        }
        if (playlists.isNotEmpty()) item("p") {
            AtvShelf("قوائم تشغيل") {
                itemsIndexed(playlists, key = { _, e -> e.id }) { _, e ->
                    FocusTile(e.title, e.thumb, 300.dp, onClick = { onOpen(e.toItem()) })
                }
            }
        }
        if (panel != null) item("panel") { panel() }
    }
}

/** رف أفقي بعنوان (نفس مسافات webOS) */
@Composable
internal fun AtvShelf(title: String, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column(Modifier.padding(top = 10.dp)) {
        Text(title, color = Color.White.copy(alpha = 0.9f), fontSize = 22.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 64.dp))
        LazyRow(
            Modifier.focusRestorer(),
            contentPadding = PaddingValues(start = 64.dp, end = 64.dp, top = 18.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            content = content,
        )
    }
}

// ------------------------------------------------------------------ الإضافة من الجوال (QR)

/** رمز QR (أسود على بطاقة بيضاء) */
@Composable
internal fun QrImage(text: String, size: Dp = 260.dp) {
    val matrix = remember(text) {
        runCatching {
            com.google.zxing.qrcode.QRCodeWriter().encode(
                text, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0,
                mapOf(com.google.zxing.EncodeHintType.MARGIN to 0,
                    com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M),
            )
        }.getOrNull()
    }
    Box(Modifier.clip(RoundedCornerShape(24.dp)).background(Color.White).padding(20.dp)) {
        Canvas(Modifier.size(size)) {
            val m = matrix ?: return@Canvas
            val n = m.width
            val cell = this.size.width / n
            for (y in 0 until n) for (x in 0 until n) if (m.get(x, y)) {
                drawRect(Color.Black, androidx.compose.ui.geometry.Offset(x * cell, y * cell),
                    androidx.compose.ui.geometry.Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}

/**
 * نافذة "إضافة من الجوال": رمز QR يفتح صفحة GitHub، والروابط اللي توصل تنحفظ فوراً.
 * mode "yt" = روابط يوتيوب. تحتها قائمة اللي انضاف مع زر حذف.
 */
@Composable
internal fun AddFromPhoneDialog(onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf<PhoneLink?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    val received = remember { mutableStateListOf<String>() }
    val local by YtLocal.items.collectAsState()
    val closeFocus = remember { FocusRequester() }
    DisposableEffect(Unit) {
        val l = PhoneLink.start(scope, "yt", onReceive = { data ->
            val url = (data["url"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
            val title = (data["title"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
            val e = YtLocal.add(url, title)
            if (e != null) { received += e.title; status = null } else status = "الرابط اللي وصل مو رابط يوتيوب (فيديو، قناة، أو قائمة تشغيل)"
            e != null
        }, onError = { status = it })
        link = l
        onDispose { l.stop() }
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
            Row(
                Modifier.widthIn(max = 1100.dp).clip(RoundedCornerShape(32.dp)).background(Color(0xC728282C))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(32.dp)).padding(40.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                link?.let { QrImage(it.url, 240.dp) }
                Spacer(Modifier.width(40.dp))
                Column(Modifier.weight(1f)) {
                    Text("أضف من يوتيوب بالجوال", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(10.dp))
                    Text("1. امسح الرمز بكاميرا الجوال\n2. الصق رابط فيديو أو قناة أو قائمة تشغيل من يوتيوب\n3. اضغط «إرسال للتلفزيون» ويظهر في تبويب يوتيوب",
                        color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp, lineHeight = 28.sp)
                    status?.let { Text(it, color = Color(0xFFFF9F0A), fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp)) }
                    if (received.isNotEmpty()) Text("✓ انضاف: " + received.joinToString("، "), color = Color(0xFF30D158), fontSize = 15.sp,
                        fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.dp))
                    if (local.isNotEmpty()) {
                        Text("المضاف (${local.size}) — اضغط للحذف", color = AtvDim, fontSize = 13.sp, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(local, key = { _, e -> e.id }) { _, e ->
                                FocusButton("✕  ${e.title.take(22)}", { YtLocal.remove(e.id) }, fontSize = 13)
                            }
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    FocusButton("تم", onClose, Modifier.focusRequester(closeFocus), fontSize = 17, primary = true)
                }
            }
        }
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(100); runCatching { closeFocus.requestFocus() } }
    }
}

// ------------------------------------------------------------------ سنجوب

private data class Qa(val icon: String, val category: String, val question: String, val short: String, val detail: String)

private val SANJOOB = listOf(
    Qa("🌤️", "العلوم والفضاء", "ليش السماء لونها أزرق؟", "لأن ضوء الشمس يتشتت في الهواء ويفضل اللون الأزرق الجميل!", "ضوء الشمس الأبيض يحتوي على كل ألوان قوس قزح! وعندما يدخل في الغلاف الجوي للأرض، يصطدم بجزيئات الهواء، فيتشتت اللون الأزرق أكثر من بقية الألوان في كل مكان، فتراه عيوننا زرقاء مبهجة!"),
    Qa("🐠", "عالم الحيوان", "كيف تتنفس الأسماك تحت الماء؟", "باستخدام الخياشيم السحرية التي تمتص الأكسجين من الماء!", "الأسماك لا تملك رئتين مثلنا، بل لديها خياشيم على جانبي رأسها تعمل كالفلتر الذكي، تأخذ الماء من الفم وتمرره على الخياشيم لتمتص الأكسجين وتتنفس بسهولة تحت أعماق البحار!"),
    Qa("🪐", "العلوم والفضاء", "كم كوكب يدور حول الشمس؟", "8 كواكب رائعة، وأجملها كوكب الأرض الذي نعيش عليه!", "مجموعتنا الشمسية تضم 8 كواكب أبطال: عطارد، الزهرة، كوكبنا الأرض، المريخ الأحمر، المشتري العملاق، زحل صاحب الحلقات الجميلة، أورانوس، ونبتون الأزرق البعيد!"),
    Qa("😴", "الصحة والنمو", "ليش لازم ننام بالليل؟", "حتى يكبر دماغك وعضلاتك وتستيقظ بطلاً قوياً وذكياً!", "أثناء النوم ليلاً، يفرز جسمك هرمون النمو، ويقوم عقلك بتنظيم وحفظ كل المعلومات والمهارات التي تعلمتها خلال يومك، وتشحن طاقتك لمغامرات يوم غد!"),
    Qa("🌧️", "الطقس والطبيعة", "من أين تأتي الغيوم والمطر؟", "من بخار الماء الذي يصعد للسماء ويتحول لقطرات مطر منعشة!", "تدفئ أشعة الشمس مياه البحار والأنهار، فيتصاعد بخار الماء الخفيف إلى السماء عالياً، وعندما يبرد يتجمع على شكل غيوم قطنية بيضاء، وعندما تصبح ثقيلة تسقط كأمطار تروي الزهور والأشجار!"),
    Qa("🍯", "عالم الحيوان", "كيف تصنع النحلة العسل اللذيذ؟", "تجمع رحيق الأزهار وتتعاون مع رفيقاتها داخل الخلية!", "تطير النحلة النشيطة بين آلاف الزهور وتمتص الرحيق الحلو، ثم تحمله إلى الخلية وتتعاون مع باقي النحل لتحويله إلى عسل شهي ومفيد يشفي ويقوي أجسادنا!"),
    Qa("💧", "الصحة والنمو", "ليش لازم نشرب موية كثير؟", "لأن أجسامنا تتكون في أغلبها من الماء لنبقى نشيطين!", "الماء هو سر الحياة والطاقة! فهو يحافظ على برودة جسمك، وينقل الغذاء لخلاياك، ويجعل عقلك يفكر بسرعة خارقة، ويحمي بشرتك وعيونك!"),
)

/** المساعد "سنجوب": أسئلة الأطفال يمين، والجواب يسار مع القراءة بالصوت */
@Composable
internal fun SanjoobDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    var sel by remember { mutableStateOf(SANJOOB.first()) }
    var speaking by remember { mutableStateOf(false) }
    val tts = remember {
        var t: android.speech.tts.TextToSpeech? = null
        t = android.speech.tts.TextToSpeech(context) { ok ->
            if (ok == android.speech.tts.TextToSpeech.SUCCESS) runCatching { t?.language = java.util.Locale("ar", "SA"); t?.setPitch(1.15f); t?.setSpeechRate(0.95f) }
        }
        t
    }
    DisposableEffect(Unit) {
        tts.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(id: String?) { speaking = true }
            override fun onDone(id: String?) { speaking = false }
            @Deprecated("") override fun onError(id: String?) { speaking = false }
        })
        onDispose { tts.stop(); tts.shutdown() }
    }
    fun speak(text: String) { tts.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "sanjoob") }
    val first = remember { FocusRequester() }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.9f)).padding(32.dp), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 1150.dp).fillMaxHeight(0.9f).clip(RoundedCornerShape(28.dp)).background(Color(0xFF0E1626))
                .border(2.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(28.dp)).padding(32.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 20.dp)) {
                    Text("🐿️", fontSize = 48.sp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("المساعد الذكي \"سنجوب\"", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                        Text("اختر أي سؤال يدور في ذهنك وسيشرحه لك سنجوب بالصوت والصورة!", color = AtvDim, fontSize = 15.sp)
                    }
                    FocusButton("إغلاق ✕", onClose, fontSize = 16)
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    LazyColumn(Modifier.weight(5f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(6.dp)) {
                        itemsIndexed(SANJOOB, key = { _, q -> q.question }) { i, q ->
                            SanjoobQuestion(q, q == sel, if (i == 0) Modifier.focusRequester(first) else Modifier) { sel = q; speak(q.detail) }
                        }
                    }
                    Column(Modifier.weight(7f).fillMaxHeight().clip(RoundedCornerShape(24.dp)).background(Color(0xFF141E33))
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(24.dp)).padding(28.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            InfoChip(sel.category, fontSize = 13, background = Color.White.copy(alpha = 0.2f))
                            Spacer(Modifier.weight(1f))
                            if (speaking) InfoChip("🔊 سنجوب يتحدث الآن…", color = Color(0xFF34D399), background = Color(0x3310B981), fontSize = 12)
                        }
                        Spacer(Modifier.height(18.dp))
                        Text("${sel.icon}  ${sel.question}", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                        Spacer(Modifier.height(16.dp))
                        Text("\"${sel.short}\"", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.1f)).padding(16.dp))
                        Spacer(Modifier.height(16.dp))
                        Text(sel.detail, color = Color(0xFFD1D1D6), fontSize = 19.sp, lineHeight = 32.sp, modifier = Modifier.weight(1f))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FocusButton(if (speaking) "🔊  أعد القراءة بالصوت" else "🗣️  اسمع إجابة سنجوب", { speak(sel.detail) }, fontSize = 17, primary = true)
                            if (speaking) { Spacer(Modifier.width(12.dp)); FocusButton("إيقاف الصوت ⏹", { tts.stop(); speaking = false }, fontSize = 15) }
                            Spacer(Modifier.weight(1f))
                            Text("نصيحة سنجوب: كُن دائم الفضول واسأل دائماً! 🌟", color = AtvDim, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(150); runCatching { first.requestFocus() } }
    }
}

@Composable
private fun SanjoobQuestion(q: Qa, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val on = focused || selected
    Row(
        modifier.fillMaxWidth().tvLift(focused, shape, 1.03f)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape).background(if (on) Color.White else Color.White.copy(alpha = 0.05f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(q.icon, fontSize = 28.sp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(q.question, color = if (on) AtvInk else Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(q.category, color = if (on) AtvInk.copy(alpha = 0.75f) else AtvDim, fontSize = 12.sp)
        }
        Text("◀", color = if (on) AtvInk else Color.White, fontSize = 18.sp)
    }
}

// ------------------------------------------------------------------ تشغيل من "التالي"

/** يكمل من مكانه: حلقة من الاشتراك تجيب المسلسل كله عشان يكمل الحلقات اللي بعدها */
internal fun playContinue(context: android.content.Context, scope: kotlinx.coroutines.CoroutineScope, items: List<ContentItem>, m: VideoMeta) {
    val sid = m.sourceId
    if (sid != null && sid.startsWith("xs:")) {
        scope.launch {
            val sources = (com.turkialawlqy.aman.data.TvRepository.state.value as? com.turkialawlqy.aman.data.TvState.Ready)?.iptv.orEmpty()
            val eps = com.turkialawlqy.aman.player.XtreamLibrary.seriesByMixId(sources, sid)?.second
            val i = eps?.indexOfFirst { it.youtubeId == m.videoId } ?: -1
            if (eps != null && i >= 0) com.turkialawlqy.aman.player.PlayerActivity.start(context, urls = eps.map { it.url }, index = i,
                sourceItemId = sid, itemIds = eps.map { it.id })
            else playWithEpisodes(context, items, m.url, m.videoId, m.sourceId)
        }
        return
    }
    playWithEpisodes(context, items, m.url, m.videoId, m.sourceId)
}
