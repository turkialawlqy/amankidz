package com.turkialawlqy.aman.ui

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turkialawlqy.aman.data.IptvSource
import com.turkialawlqy.aman.data.LocalStore
import com.turkialawlqy.aman.link.PhoneLink
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * إعدادات التطبيق المستقل — نفس أقسام webOS:
 * الاشتراكات، إضافة اشتراك، الرقابة الأبوية، المشاهدة، عن التطبيق.
 */

private val Green = Color(0xFF30D158)
private val Orange = Color(0xFFFF9F0A)
private val Red = Color(0xFFFF453A)
private val Ink = Color(0xFF0B0B0D)

private enum class Sec(val label: String) { SUBS("الاشتراكات"), ADD("إضافة اشتراك"), PARENTAL("الرقابة الأبوية"), WATCH("المشاهدة"), ABOUT("عن التطبيق") }

@Composable
fun AtvSettingsScreen(onBack: () -> Unit, onExit: () -> Unit) {
    val settings by LocalStore.settings.collectAsState()
    var unlocked by remember { mutableStateOf(settings.pin == null) }
    if (!unlocked) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)), contentAlignment = Alignment.Center) {
            AtvPinPad("أدخل رمز ولي الأمر", onDone = { LocalStore.checkPin(it).also { ok -> if (ok) unlocked = true } }, onCancel = onBack)
        }
        return
    }
    val sources by LocalStore.sources.collectAsState()
    var sec by remember { mutableStateOf(if (sources.isEmpty()) Sec.ADD else Sec.SUBS) }
    var toast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toast) { if (toast != null) { delay(3000); toast = null } }
    val first = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0D))) {
        Row(Modifier.fillMaxSize()) {
            // القائمة الجانبية
            Column(Modifier.width(340.dp).fillMaxHeight().padding(start = 56.dp, end = 24.dp, top = 64.dp, bottom = 48.dp)) {
                Text("الإعدادات", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(40.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Sec.entries.forEach { s ->
                        SideItem(s.label, s == sec, if (s == sec) Modifier.focusRequester(first) else Modifier) { sec = s }
                    }
                }
                AtvPill("رجوع", onBack, Modifier.fillMaxWidth(), height = 48)
            }
            // المحتوى
            LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(start = 32.dp, end = 64.dp, top = 64.dp, bottom = 64.dp)) {
                item(sec) {
                    when (sec) {
                        Sec.SUBS -> SubsSection(sources, { toast = it }) { sec = Sec.ADD }
                        Sec.ADD -> {
                            SectionTitle("إضافة اشتراك", "Xtream Codes أو رابط M3U — تقدر تضيف أكثر من اشتراك")
                            AddSourcePanel { toast = "تمت إضافة «$it»" }
                        }
                        Sec.PARENTAL -> ParentalSection(settings) { toast = it }
                        Sec.WATCH -> WatchSection(settings) { toast = it }
                        Sec.ABOUT -> AboutSection(onBack, onExit)
                    }
                }
            }
        }
        toast?.let {
            Text("✓  $it", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp).clip(RoundedCornerShape(50))
                    .background(Color(0xE628282C)).border(1.dp, Green.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .padding(horizontal = 26.dp, vertical = 12.dp))
        }
    }
    LaunchedEffect(Unit) { delay(80); runCatching { first.requestFocus() } }
}

@Composable
private fun SideItem(label: String, selected: Boolean, modifier: Modifier, onFocus: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Text(
        label, fontSize = 18.sp, fontWeight = FontWeight.Bold,
        color = if (focused) Ink else Color.White.copy(alpha = if (selected) 1f else 0.7f),
        modifier = modifier.fillMaxWidth().tvLift(focused, shape, 1.04f)
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() }
            .clip(shape).background(when { focused -> Color.White; selected -> Color.White.copy(alpha = 0.14f); else -> Color.Transparent })
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onFocus)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    )
}

@Composable
private fun SectionTitle(title: String, sub: String? = null) {
    Column(Modifier.padding(bottom = 28.dp)) {
        Text(title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
        sub?.let { Text(it, color = Color.White.copy(alpha = 0.5f), fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp)) }
    }
}

/** صف زجاجي: العنوان والشرح يمين، الأزرار يسار */
@Composable
private fun GlassRow(title: String, sub: String? = null, below: (@Composable () -> Unit)? = null, controls: (@Composable () -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(18.dp)).background(Color(0x14FFFFFF))
            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(18.dp)).padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                sub?.let { Text(it, color = Color.White.copy(alpha = 0.5f), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp)) }
            }
            if (controls != null) {
                Spacer(Modifier.width(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { controls() }
            }
        }
        below?.invoke()
    }
}

/** زر كبسولة صغير (مثل atv-osd-pill) */
@Composable
internal fun AtvPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, active: Boolean = false, danger: Boolean = false,
                     primary: Boolean = false, height: Int = 44) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    Box(
        modifier.height(height.dp).tvLift(focused, shape, 1.08f)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(when {
                focused -> Color.White
                primary -> Color.White.copy(alpha = 0.92f)
                danger -> Red.copy(alpha = 0.22f)
                active -> Color.White.copy(alpha = 0.30f)
                else -> Color.White.copy(alpha = 0.14f)
            })
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            color = when { focused || primary -> Ink; danger -> Color(0xFFFF8A80); else -> Color.White })
    }
}

// ------------------------------------------------------------------ الاشتراكات

@Composable
private fun SubsSection(list: List<IptvSource>, toast: (String) -> Unit, onAdd: () -> Unit) {
    val scope = rememberCoroutineScope()
    val tests = remember { mutableStateMapOf<String, Pair<Boolean?, String>>() }
    var confirm by remember { mutableStateOf<String?>(null) }
    SectionTitle("الاشتراكات", "الاشتراك الأول هو الافتراضي في صفحات البث والأفلام والمسلسلات")
    if (list.isEmpty()) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x14FFFFFF)).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text("ما فيه اشتراكات بعد", color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp)
            Spacer(Modifier.height(18.dp))
            AtvPill("إضافة اشتراك", onAdd, primary = true, height = 48)
        }
    }
    list.forEachIndexed { i, s ->
        val host = runCatching { java.net.URI(s.url).authority }.getOrNull() ?: s.url
        val t = tests[s.id]
        GlassRow(
            title = s.name + if (i == 0 && list.size > 1) "   · الافتراضي" else "",
            sub = "$host · ${s.username}",
            below = t?.let { (ok, text) -> {
                Text(if (ok == null) "جاري الاختبار…" else text, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    color = when (ok) { null -> Color.White.copy(alpha = 0.5f); true -> Green; false -> Orange },
                    modifier = Modifier.padding(top = 10.dp))
            } },
        ) {
            AtvPill("اختبار", {
                tests[s.id] = null to ""
                scope.launch { val (ok, msg) = LocalStore.testSource(s.url, s.username.orEmpty(), s.password.orEmpty()); tests[s.id] = ok to msg }
            })
            if (i > 0) AtvPill("اجعله الافتراضي", { LocalStore.makePrimary(s.id); toast("صار الاشتراك الافتراضي") })
            if (confirm == s.id) {
                AtvPill("تأكيد الحذف", {
                    com.turkialawlqy.aman.player.XtreamLibrary.forget(s)
                    LocalStore.removeSource(s.id); confirm = null; toast("تم حذف الاشتراك")
                }, danger = true)
                AtvPill("إلغاء", { confirm = null })
            } else AtvPill("حذف", { confirm = s.id }, danger = true)
        }
    }
}

// ------------------------------------------------------------------ إضافة اشتراك

@Composable
internal fun AddSourcePanel(onAdded: (String) -> Unit) {
    var phone by remember { mutableStateOf(true) }
    Column {
        AtvSegment(listOf("phone" to "من الجوال", "manual" to "إدخال يدوي"), if (phone) "phone" else "manual", { phone = it == "phone" },
            Modifier.padding(bottom = 28.dp))
        if (phone) PhonePairing(onAdded) else ManualForm(onAdded)
    }
}

@Composable
private fun PhonePairing(onAdded: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf<PhoneLink?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    val received = remember { mutableStateListOf<String>() }
    DisposableEffect(Unit) {
        val l = PhoneLink.start(scope, "src", onReceive = { data ->
            val src = LocalStore.addFromPhone(data)
            if (src != null) { received += src.name; status = null; onAdded(src.name) }
            else status = "وصلت بيانات ناقصة — تأكد من الرابط واسم المستخدم وكلمة المرور"
            src != null
        }, onError = { status = it })
        link = l
        onDispose { l.stop() }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        link?.let { QrImage(it.url, 230.dp) }
        Spacer(Modifier.width(48.dp))
        Column(Modifier.widthIn(max = 460.dp)) {
            Text("امسح الرمز بكاميرا جوالك", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(14.dp))
            Text("١. تفتح لك صفحة في الجوال.\n٢. اكتب بيانات الاشتراك (أو الصق رابط M3U).\n٣. اضغط «إرسال للتلفزيون» ويُحفظ هنا تلقائياً.",
                color = Color.White.copy(alpha = 0.7f), fontSize = 17.sp, lineHeight = 30.sp)
            Text("البيانات تُشفَّر في جوالك ولا يقدر يقرأها إلا هذا التلفزيون. تقدر تضيف أكثر من اشتراك بنفس الرمز.",
                color = Color.White.copy(alpha = 0.4f), fontSize = 14.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 18.dp))
            received.forEach { Text("✓  تمت إضافة «$it»", color = Green, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp)) }
            status?.let { Text(it, color = Orange, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp)) }
            if (status == null && received.isEmpty()) Text("بانتظار البيانات من الجوال…", color = Color.White.copy(alpha = 0.45f), fontSize = 14.sp,
                modifier = Modifier.padding(top = 22.dp))
        }
    }
}

@Composable
private fun TvField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "",
                    password: Boolean = false, keyboard: KeyboardType = KeyboardType.Text) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
        BasicTextField(
            value, onChange, singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 18.sp, textDirection = TextDirection.Ltr),
            cursorBrush = SolidColor(Color.White),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth().height(56.dp).onFocusChanged { focused = it.isFocused }
                .clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = if (focused) 0.18f else 0.08f))
                .border(2.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(12.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp),
            decorationBox = { inner ->
                Box { if (value.isEmpty()) Text(placeholder, color = Color.White.copy(alpha = 0.25f), fontSize = 18.sp); inner() }
            },
        )
    }
}

@Composable
private fun ManualForm(onAdded: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    Column(Modifier.widthIn(max = 680.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        TvField("اسم الاشتراك (اختياري)", name, { name = it }, placeholder = "مثلاً: اشتراك البيت")
        TvField("رابط السيرفر أو رابط M3U", url, { url = it }, placeholder = "http://example.com:8080", keyboard = KeyboardType.Uri)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TvField("اسم المستخدم", user, { user = it }, Modifier.weight(1f))
            TvField("كلمة المرور", pass, { pass = it }, Modifier.weight(1f), password = true)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            AtvPill(if (busy) "جاري التحقق…" else "تحقّق واحفظ", {
                if (busy) return@AtvPill
                val n = LocalStore.normalize(name, url, user, pass)
                if (n == null) { msg = false to "أكمل رابط السيرفر واسم المستخدم وكلمة المرور (أو الصق رابط M3U كامل)"; return@AtvPill }
                busy = true; msg = null
                scope.launch {
                    val (ok, text) = LocalStore.testSource(n.url, n.username, n.password)
                    busy = false
                    if (!ok) { msg = false to text; return@launch }
                    LocalStore.addSource(n.name, n.url, n.username, n.password)?.let { src ->
                        msg = true to "تمت إضافة «${src.name}» — $text"
                        name = ""; url = ""; user = ""; pass = ""
                        onAdded(src.name)
                    }
                }
            }, primary = true, height = 56)
            msg?.let { (ok, t) ->
                Spacer(Modifier.width(16.dp))
                Text(t, color = if (ok) Green else Orange, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ------------------------------------------------------------------ الرقابة الأبوية

private val LIMITS = listOf<Int?>(null, 30, 60, 90, 120, 180)
private val STUDY = listOf(15 to 17, 16 to 18, 17 to 19)
private val BEDTIMES = listOf(20, 21, 22)

@Composable
private fun ParentalSection(st: LocalStore.Settings, toast: (String) -> Unit) {
    var pinMode by remember { mutableStateOf<String?>(null) } // set | confirm
    var firstPin by remember { mutableStateOf("") }
    when (pinMode) {
        "set" -> { AtvPinPad("اختر رمزاً من 4 أرقام", guarded = false, errorText = "رمز سهل التخمين — اختر رمزاً آخر",
            onDone = { p -> if (LocalStore.isWeakPin(p)) false else { firstPin = p; pinMode = "confirm"; true } },
            onCancel = { pinMode = null }); return }
        "confirm" -> { AtvPinPad("أعد إدخال الرمز للتأكيد", guarded = false, errorText = "الرمزان غير متطابقين",
            onDone = { p -> if (p != firstPin) false else { LocalStore.setPin(p); firstPin = ""; pinMode = null; toast("تم حفظ الرمز"); true } },
            onCancel = { firstPin = ""; pinMode = null }); return }
    }
    val watched by com.turkialawlqy.aman.control.WatchTracker.usedSec.collectAsState()
    SectionTitle("الرقابة الأبوية", "كل الإعدادات محفوظة في هذا التلفزيون فقط")
    GlassRow("رمز ولي الأمر", if (st.pin != null) "مفعّل — يُطلب لفتح الإعدادات والخروج من التطبيق" else "غير مفعّل") {
        AtvPill(if (st.pin != null) "تغيير" else "تفعيل", { pinMode = "set" })
        if (st.pin != null) AtvPill("إلغاء", { LocalStore.setPin(null); toast("تم إلغاء الرمز") }, danger = true)
    }
    GlassRow("حد المشاهدة اليومي", "شوهد اليوم: ${watched / 60} دقيقة${st.dailyLimitMin?.let { " من $it" } ?: ""}") {
        LIMITS.forEach { m ->
            AtvPill(m?.let { if (it >= 60) "${if (it % 60 == 0) "${it / 60}" else "${it / 60.0}"} س" else "$it د" } ?: "بدون",
                { LocalStore.updateSettings { s -> s.copy(dailyLimitMin = m) } }, active = st.dailyLimitMin == m)
        }
    }
    GlassRow("وقت المذاكرة", "يتوقف التشغيل خلاله يومياً${if (st.pin != null) "" else " — فعّل الرمز حتى ما يقدر الطفل يغيّره"}") {
        AtvPill("بدون", { LocalStore.updateSettings { it.copy(studyEnabled = false) } }, active = !st.studyEnabled)
        STUDY.forEach { (a, b) ->
            AtvPill("${LocalStore.formatHour(a)} – ${LocalStore.formatHour(b)}",
                { LocalStore.updateSettings { it.copy(studyEnabled = true, studyStartHour = a, studyEndHour = b) } },
                active = st.studyEnabled && st.studyStartHour == a && st.studyEndHour == b)
        }
    }
    GlassRow("وقت النوم", "يتوقف التشغيل من الساعة المختارة حتى ${LocalStore.formatHour(st.wakeHour)}") {
        AtvPill("بدون", { LocalStore.updateSettings { it.copy(bedtimeEnabled = false) } }, active = !st.bedtimeEnabled)
        BEDTIMES.forEach { h ->
            AtvPill(LocalStore.formatHour(h), { LocalStore.updateSettings { it.copy(bedtimeEnabled = true, bedtimeHour = h) } },
                active = st.bedtimeEnabled && st.bedtimeHour == h)
        }
    }
    GlassRow("المحتوى للكبار", "تصنيفات الكبار في الاشتراك مخفية دائماً")
}

// ------------------------------------------------------------------ المشاهدة

@Composable
private fun WatchSection(st: LocalStore.Settings, toast: (String) -> Unit) {
    val context = LocalContext.current
    val tracks = remember { context.getSharedPreferences("tracks", android.content.Context.MODE_PRIVATE) }
    var lang by remember { mutableStateOf(tracks.getString("audio", "ar") ?: "ar") }
    SectionTitle("المشاهدة")
    GlassRow("لغة الصوت المفضلة", "تُختار تلقائياً إذا كانت متوفرة في الحلقة") {
        listOf("ar" to "العربية", "en" to "English").forEach { (id, label) ->
            AtvPill(label, { tracks.edit().putString("audio", id).apply(); lang = id; LocalStore.updateSettings { it.copy(audioLang = id) } }, active = lang == id)
        }
    }
    GlassRow("تحميل المحتوى مسبقاً", if (st.autoDownload) "مفعّل — الحلقات تتحمّل للمشاهدة بدون إنترنت" else "متوقف — ما يتحمّل أي شي") {
        AtvPill("تشغيل", { LocalStore.updateSettings { it.copy(autoDownload = true) } }, active = st.autoDownload)
        AtvPill("إيقاف", { LocalStore.updateSettings { it.copy(autoDownload = false) } }, active = !st.autoDownload)
    }
    GlassRow("حفظ اللي تمت مشاهدته", "يبقى محفوظ بالتلفزيون عشان يفتح أسرع المرة الجاية") {
        AtvPill("تشغيل", { LocalStore.updateSettings { it.copy(saveWatched = true) } }, active = st.saveWatched)
        AtvPill("إيقاف", { LocalStore.updateSettings { it.copy(saveWatched = false) } }, active = !st.saveWatched)
    }
    GlassRow("مسح «متابعة المشاهدة»", "يمسح أماكن التوقف المحفوظة لكل الحلقات والأفلام") {
        AtvPill("مسح", { com.turkialawlqy.aman.player.ResumeStore.clearAll(); toast("تم المسح") }, danger = true)
    }
    GlassRow("تفريغ الذاكرة المؤقتة", "يعيد تحميل قوائم الاشتراك من جديد") {
        AtvPill("تفريغ", {
            LocalStore.sources.value.forEach { com.turkialawlqy.aman.player.XtreamLibrary.forget(it) }
            LocalStore.updateSettings { it } // يعيد بناء الصفحات
            toast("تم التفريغ")
        })
    }
}

// ------------------------------------------------------------------ عن التطبيق

@Composable
private fun AboutSection(onBack: () -> Unit, onExit: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    val update by com.turkialawlqy.aman.control.AppUpdater.status.collectAsState()
    SectionTitle("عن التطبيق")
    GlassRow("أمان كيدز", "الإصدار ${com.turkialawlqy.aman.BuildConfig.VERSION_NAME} · مشغّل IPTV ويوتيوب بدون أي ربط خارجي")
    val updateText = when (val u = update) {
        is com.turkialawlqy.aman.control.AppUpdater.Status.Downloading -> "جاري تنزيل ${u.release.versionName}… ${u.percent}%"
        is com.turkialawlqy.aman.control.AppUpdater.Status.Ready -> "الإصدار ${u.release.versionName} جاهز للتثبيت"
        is com.turkialawlqy.aman.control.AppUpdater.Status.Failed -> u.message
        else -> "اضغط للبحث عن إصدار جديد"
    }
    GlassRow("التحديثات", updateText) {
        AtvPill("بحث عن تحديث", { com.turkialawlqy.aman.control.AppUpdater.checkNow() })
    }
    GlassRow("إعادة ضبط التطبيق", "يحذف الاشتراكات والإعدادات وسجل المشاهدة من هذا التلفزيون") {
        if (confirm) {
            AtvPill("تأكيد", {
                LocalStore.sources.value.forEach { com.turkialawlqy.aman.player.XtreamLibrary.forget(it) }
                LocalStore.factoryReset()
                com.turkialawlqy.aman.player.ResumeStore.clearAll()
                com.turkialawlqy.aman.link.YtLocal.items.value.forEach { com.turkialawlqy.aman.link.YtLocal.remove(it.id) }
                onBack()
            }, danger = true)
            AtvPill("إلغاء", { confirm = false })
        } else AtvPill("إعادة ضبط", { confirm = true }, danger = true)
    }
    GlassRow("الخروج من التطبيق") { AtvPill("خروج", onExit) }
}

// ------------------------------------------------------------------ لوحة الرمز

/**
 * إدخال 4 أرقام (أزرار الشاشة أو أرقام الريموت).
 * guarded = رمز موجود: يطبّق القفل المؤقت بعد محاولات خاطئة كثيرة.
 */
@Composable
internal fun AtvPinPad(title: String, onDone: (String) -> Boolean, onCancel: () -> Unit, guarded: Boolean = true, errorText: String = "الرمز غير صحيح") {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val lock by produceState(if (guarded) LocalStore.pinLockRemaining() else 0, error) {
        while (guarded) { value = LocalStore.pinLockRemaining(); if (value <= 0) break; delay(1000) }
    }
    val first = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    fun digit(d: Char) {
        if (lock > 0 || pin.length >= 4) return
        error = false
        pin += d
        if (pin.length == 4) {
            val p = pin
            scope.launch { delay(120); if (!onDone(p)) { error = true; pin = "" } }
        }
    }
    Column(
        Modifier.width(460.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xF21C1C1E))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(28.dp))
            .onPreviewKeyEvent { ev ->
                val d = remoteDigit(ev)
                when { d != null -> { digit(d); true }; remoteDelete(ev) -> { pin = pin.dropLast(1); true }; else -> false }
            }
            .padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(24.dp))
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { i -> Box(Modifier.size(16.dp).clip(CircleShape).background(if (error) Red else if (pin.length > i) Color.White else Color.White.copy(alpha = 0.2f))) }
            }
        }
        Text(if (lock > 0) "محاولات خاطئة كثيرة — انتظر $lock ثانية" else if (error) errorText else "",
            color = Red, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.height(36.dp).padding(top = 12.dp))
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            Column(Modifier.width(288.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("إلغاء", "0", "⌫")).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { k ->
                            PadKey(k, Modifier.weight(1f).then(if (k == "1") Modifier.focusRequester(first) else Modifier)) {
                                when (k) { "إلغاء" -> onCancel(); "⌫" -> pin = pin.dropLast(1); else -> digit(k[0]) }
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { delay(60); runCatching { first.requestFocus() } }
}

@Composable
private fun PadKey(label: String, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.height(64.dp).tvLift(focused, shape, 1.08f).onFocusChanged { focused = it.isFocused }
            .clip(shape).background(if (focused) Color.White else Color.White.copy(alpha = 0.1f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (focused) Ink else Color.White, fontSize = if (label.length > 1) 16.sp else 24.sp, fontWeight = FontWeight.Bold) }
}
