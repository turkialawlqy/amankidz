package com.turkialawlqy.aman.ui

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turkialawlqy.aman.data.CastMember
import com.turkialawlqy.aman.data.ContentItem
import com.turkialawlqy.aman.data.episodeLabel
import com.turkialawlqy.aman.data.episodeNumber
import com.turkialawlqy.aman.offline.OfflineDownloader
import com.turkialawlqy.aman.offline.OfflineStore
import com.turkialawlqy.aman.player.PlayerActivity
import com.turkialawlqy.aman.player.ResumeStore

/*
 * صفحة تفاصيل المسلسل أو الفيلم (مثل شاهد):
 * الوصف والسنة والتصنيف + الخلفية، ثم الحلقات، ثم طاقم العمل (ضغطة على ممثل = صفحته).
 * تصميم مسطّح: ألوان سادة، بدون تدرّجات.
 */

private val PAD = 44.dp

/** معلومات مختصرة: "2024 · دراما، كوميدي · 30 حلقة" */
internal fun metaLine(item: ContentItem, episodes: Int? = null): String =
    listOfNotNull(
        item.year?.toString(),
        item.genres.take(3).takeIf { it.isNotEmpty() }?.joinToString("، "),
        episodes?.let { "$it حلقة" },
        if (item.educational) "تعليمي" else null,
    ).joinToString("  ·  ")

@Composable
fun DetailsScreen(entry: ContentItem, children: List<ContentItem>, onOpenActor: (CastMember) -> Unit) {
    val context = LocalContext.current
    val resume by ResumeStore.progress.collectAsState()
    val savedIds by OfflineStore.completeIds.collectAsState()
    val dl by OfflineDownloader.downloading.collectAsState()
    val q by OfflineDownloader.queued.collectAsState()
    val playFocus = remember { FocusRequester() }
    val isSeries = entry.kind == "mix"
    val episodes = if (isSeries) children else emptyList()

    fun playFrom(i: Int) {
        if (isSeries) {
            if (episodes.isEmpty()) return
            PlayerActivity.start(context, urls = episodes.map { it.url }, index = i.coerceIn(0, episodes.size - 1),
                sourceItemId = entry.id, itemIds = episodes.map { it.id })
        } else {
            PlayerActivity.start(context, urls = listOf(entry.url), index = 0, itemIds = listOf(entry.id))
        }
    }
    // أول حلقة ما خلصت
    val k = episodes.indexOfFirst { (resume[it.youtubeId] ?: 0f) in 0.02f..0.95f }
        .takeIf { it >= 0 } ?: episodes.indexOfFirst { (resume[it.youtubeId] ?: 0f) < 0.95f }.coerceAtLeast(0)
    val started = if (isSeries) episodes.any { (resume[it.youtubeId] ?: 0f) > 0.02f } else (resume[entry.youtubeId] ?: 0f) > 0.02f
    val primary = when {
        isSeries && episodes.isEmpty() -> null
        isSeries && started -> "تابع ${episodes.episodeLabel(k)}"
        isSeries -> "شاهد الحلقة 1"
        started -> "استئناف"
        else -> "تشغيل"
    }
    // المواسم: تبويب لكل موسم (يبدأ على موسم الحلقة اللي بتكملها)
    val seasons = episodes.map { it.seasonNo }.distinct().sorted()
    var season by remember(entry.id) { mutableStateOf(episodes.getOrNull(k)?.seasonNo ?: seasons.firstOrNull() ?: 1) }
    if (seasons.isNotEmpty() && season !in seasons) season = seasons.first()
    val shown = if (seasons.size > 1) episodes.filter { it.seasonNo == season } else episodes
    val image = entry.backdropUrl ?: entry.thumbnailUrl ?: episodes.firstOrNull()?.thumbnailUrl

    val glass = GlassStyle
    val onFollow: (() -> Unit)? = if (isSeries && entry.id.startsWith("xs:")) ({
        val rest = entry.id.removePrefix("xs:")
        com.turkialawlqy.aman.control.SeriesFollow.toggle(entry, episodes, rest.substringBeforeLast(':'), rest.substringAfterLast(':'))
    }) else null
    LazyColumn(
        Modifier.fillMaxSize().background(Background),
        contentPadding = PaddingValues(bottom = 48.dp),
    ) {
        if (glass) item("head") {
            GlassDetailsHeader(entry, image, episodes.size, isSeries, primary, playFocus, onPlay = { playFrom(if (started) k else 0) }, onFollow = onFollow)
        } else item("head") {
            Row(
                Modifier.fillMaxWidth().height(330.dp).padding(start = PAD, end = PAD, top = 32.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(0.46f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    Text(
                        entry.title, color = TextMain, fontSize = 34.sp, fontWeight = FontWeight.Bold,
                        maxLines = 2, lineHeight = 44.sp, overflow = TextOverflow.Ellipsis,
                    )
                    val meta = metaLine(entry, if (isSeries) episodes.size else null)
                    if (meta.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(meta, color = TextDim, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                    if (entry.tags.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            entry.tags.take(4).forEach { InfoChip(it) }
                        }
                    }
                    if (!entry.description.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            entry.description, color = TextMain.copy(alpha = 0.88f), fontSize = 16.sp, lineHeight = 25.sp,
                            maxLines = 4, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (primary != null) {
                            FocusButton(primary, { playFrom(if (started) k else 0) }, Modifier.focusRequester(playFocus), fontSize = 17)
                        }
                        // مسلسل من مكتبة الاشتراك: "تابعه" — الحلقات الجديدة تتحمّل لحالها (كله على التلفزيون)
                        if (isSeries && entry.id.startsWith("xs:")) {
                            val followed by com.turkialawlqy.aman.control.SeriesFollow.keys.collectAsState()
                            val on = entry.id in followed
                            FocusButton(if (on) "تتابعه ✓" else "تابع المسلسل", {
                                val rest = entry.id.removePrefix("xs:")
                                val srcId = rest.substringBeforeLast(':')
                                com.turkialawlqy.aman.control.SeriesFollow.toggle(entry, episodes, srcId, rest.substringAfterLast(':'))
                            }, fontSize = 17, selected = on)
                        }
                    }
                }
                Spacer(Modifier.width(32.dp))
                Box(Modifier.weight(0.54f).fillMaxHeight().clip(RoundedCornerShape(CardRadius)).background(Surface)) {
                    coil3.compose.AsyncImage(
                        model = image, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        if (glass && episodes.isNotEmpty()) {
            item("ep-title") {
                Column(Modifier.padding(start = PAD, end = PAD, top = 18.dp, bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("قائمة الحلقات", color = TextMain, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(12.dp))
                        InfoChip("${episodes.size} حلقة متوفرة", fontSize = 13)
                    }
                    if (seasons.size > 1) {
                        LazyRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(seasons, key = { _, sn -> "s$sn" }) { _, sn ->
                                FocusButton("الموسم $sn", { season = sn }, selected = sn == season, fontSize = 15)
                            }
                        }
                    }
                }
            }
            shown.chunked(4).forEachIndexed { r, chunk ->
                item("ep-row-$season-$r") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = PAD, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        chunk.forEach { v ->
                            val idx = episodes.indexOf(v)
                            EpisodeCard(
                                label = "${episodes.episodeLabel(idx)}: ${v.title}",
                                progress = resume[v.youtubeId],
                                saved = v.youtubeId in savedIds,
                                downloadPercent = dl[v.youtubeId],
                                modifier = Modifier.weight(1f),
                                onClick = { playFrom(idx) },
                            )
                        }
                        repeat(4 - chunk.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        } else if (episodes.isNotEmpty()) item("episodes") {
            Column(Modifier.padding(top = 22.dp)) {
                if (seasons.size > 1) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = PAD),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(seasons, key = { _, sn -> "s$sn" }) { _, sn ->
                            FocusButton("الموسم $sn", { season = sn }, selected = sn == season, fontSize = 15)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                } else {
                    SectionTitle("الحلقات", count = episodes.size, horizontalPadding = PAD, compact = true)
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = PAD, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(shown, key = { _, v -> v.id }) { _, v ->
                        val idx = episodes.indexOf(v)
                        FocusTile(
                            title = v.title,
                            imageUrl = v.thumbnailUrl ?: entry.backdropUrl ?: entry.thumbnailUrl,
                            width = 240.dp,
                            subtitle = "${episodes.episodeNumber(idx)}" + if ((resume[v.youtubeId] ?: 0f) >= 0.95f) " · شاهدتها" else "",
                            offlineBadge = if (v.youtubeId in savedIds) OFFLINE_BADGE else null,
                            progress = resume[v.youtubeId],
                            downloadPercent = dl[v.youtubeId],
                            queued = v.youtubeId in q,
                            onClick = { playFrom(idx) },
                        )
                    }
                }
            }
        }
        if (entry.castList.isNotEmpty()) item("cast") {
            Column(Modifier.padding(top = 18.dp)) {
                SectionTitle("طاقم العمل", horizontalPadding = PAD, compact = true)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = PAD, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    itemsIndexed(entry.castList, key = { i, c -> "${c.id ?: c.name}-$i" }) { _, c ->
                        CastTile(c) { onOpenActor(c) }
                    }
                }
            }
        }
    }
    LaunchedEffect(entry.id) { runCatching { playFocus.requestFocus() } }
}

/** رأس صفحة التفاصيل بأسلوب السينما: الخلفية على الشاشة كلها، البوستر بالطرف، والاسم كبير */
@Composable
private fun GlassDetailsHeader(
    entry: ContentItem,
    image: String?,
    episodeCount: Int,
    isSeries: Boolean,
    primary: String?,
    playFocus: FocusRequester,
    onPlay: () -> Unit,
    onFollow: (() -> Unit)?,
) {
    val h = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.6f).dp
    Box(Modifier.fillMaxWidth().height(h)) {
        KenBurnsImage(entry.backdropUrl ?: image, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
            0f to Background.copy(alpha = 0.25f), 0.55f to Background.copy(alpha = 0.45f), 1f to Background)))
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = PAD, end = PAD, bottom = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            // البوستر
            Box(Modifier.width(130.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(14.dp)).background(Surface)) {
                coil3.compose.AsyncImage(model = entry.thumbnailUrl ?: image, contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isSeries && episodeCount > 0) InfoChip("$episodeCount حلقة", color = Color(0xFF0A0A0E), background = Color.White, fontSize = 13)
                    InfoChip("مناسب للأطفال ✓", color = Color(0xFF4ADE80), background = Color(0x2622C55E), fontSize = 13)
                    entry.tags.take(3).forEach { InfoChip(it, fontSize = 13) }
                }
                Spacer(Modifier.height(8.dp))
                Text(entry.title, color = TextMain, fontSize = 40.sp, fontWeight = FontWeight.Black,
                    maxLines = 2, lineHeight = 50.sp, overflow = TextOverflow.Ellipsis)
                val meta = metaLine(entry, if (isSeries) episodeCount else null)
                if (meta.isNotBlank()) Text(meta, color = TextDim, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
                if (!entry.description.isNullOrBlank()) Text(
                    entry.description, color = TextMain.copy(alpha = 0.8f), fontSize = 16.sp, lineHeight = 24.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp),
                )
            }
            Spacer(Modifier.width(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (primary != null) FocusButton("▶  $primary", onPlay, Modifier.focusRequester(playFocus), fontSize = 18, primary = true)
                if (onFollow != null) {
                    val followed by com.turkialawlqy.aman.control.SeriesFollow.keys.collectAsState()
                    val on = entry.id in followed
                    FocusButton(if (on) "تتابعه ✓" else "تابع المسلسل", onFollow, fontSize = 17, selected = on)
                }
            }
        }
    }
}

/** حلقة في شبكة الحلقات: زر تشغيل صغير + الاسم، والمحدد أبيض */
@Composable
private fun EpisodeCard(label: String, progress: Float?, saved: Boolean, downloadPercent: Int?, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.height(76.dp)
            .tvLift(focused, shape, scaleTo = 1.04f)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) Color.White else Color(0x14FFFFFF))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(if (focused) Color(0x1F000000) else Color(0xFF0E0E12)),
                contentAlignment = Alignment.Center) {
                Text("▶", color = if (focused) Color(0xFF0A0A0E) else Color.White, fontSize = 16.sp)
            }
            Spacer(Modifier.width(14.dp))
            Text(label, color = if (focused) Color(0xFF0A0A0E) else TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (downloadPercent != null) Text("$downloadPercent%", color = if (focused) Color(0xFF0A0A0E) else TextDim, fontSize = 13.sp)
            else if (saved) Text(OFFLINE_BADGE, color = if (focused) Color(0xFF15803D) else OfflineGreen, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        val p = progress
        if (p != null && p > 0.02f) Box(
            Modifier.align(Alignment.BottomStart).fillMaxWidth(p.coerceIn(0f, 1f)).height(3.dp)
                .background(if (focused) Color(0xFF0A0A0E) else Color.White)
        )
    }
}

/** صورة الممثل دائرية + اسمه + دوره */
@Composable
private fun CastTile(c: CastMember, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "cast")
    Column(
        Modifier.width(120.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(104.dp).clip(CircleShape).background(Surface2)
                .then(if (focused) Modifier.border(3.dp, Color.White, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (c.photo.isNullOrBlank()) {
                Text(c.name.take(1), color = TextDim, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            } else {
                coil3.compose.AsyncImage(
                    model = c.photo, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(c.name, color = if (focused) TextMain else TextDim, fontSize = 14.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!c.character.isNullOrBlank()) {
            Text(c.character, color = TextDim.copy(alpha = 0.75f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** صفحة الممثل: صورته واسمه وكل اللي عندك له */
@Composable
fun ActorScreen(actor: CastMember, items: List<ContentItem>, onOpen: (ContentItem) -> Unit) {
    val works = items.filter { it.parentId == null && it.castList.any { c -> c.same(actor) } }
    val first = remember { FocusRequester() }
    Column(Modifier.fillMaxSize().background(Background).padding(top = 40.dp)) {
        Row(Modifier.padding(horizontal = PAD), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(132.dp).clip(CircleShape).background(Surface2), contentAlignment = Alignment.Center) {
                if (actor.photo.isNullOrBlank()) {
                    Text(actor.name.take(1), color = TextDim, fontSize = 48.sp, fontWeight = FontWeight.Bold)
                } else {
                    coil3.compose.AsyncImage(
                        model = actor.photo, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(24.dp))
            Column {
                Text(actor.name, color = TextMain, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("${works.size} ${if (works.size in 3..10) "أعمال" else "عمل"} عندك", color = TextDim, fontSize = 16.sp)
            }
        }
        Spacer(Modifier.height(24.dp))
        SectionTitle("أعماله", horizontalPadding = PAD, compact = true)
        LazyRow(
            contentPadding = PaddingValues(horizontal = PAD, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(works, key = { _, w -> w.id }) { i, w ->
                FocusTile(
                    title = w.title,
                    imageUrl = w.thumbnailUrl ?: w.backdropUrl,
                    width = 260.dp,
                    subtitle = w.year?.toString(),
                    modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                    onClick = { onOpen(w) },
                )
            }
        }
    }
    LaunchedEffect(actor) { runCatching { first.requestFocus() } }
}
