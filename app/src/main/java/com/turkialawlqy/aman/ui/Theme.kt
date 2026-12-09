package com.turkialawlqy.aman.ui

import android.content.Context
import androidx.compose.material3.Typography
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.turkialawlqy.aman.R

/**
 * الثيمات:
 *  - "سينما" (الافتراضي): أسلوب التلفزيونات الحديثة — خلفية غامقة تاخذ ألوان المحدد (ضبابية)،
 *    بطاقات كبيرة ترتفع وتكبر مع ظل لما تتحدد، تبويبات فوق داخل كبسولة زجاجية، ومشغّل بسيط.
 *  - "نتفلكس": أسود + أحمر، تصميم مسطّح.
 * (الثيم القديم "شاهد" صار يفتح "سينما".)
 * كل الألوان في التطبيق تقرأ من [AppThemes.current]، فتغيير الثيم من اللوحة يعيد الرسم فوراً.
 */
data class AppTheme(
    val id: String,
    val name: String,
    val background: Color,
    val surface: Color,       // القائمة الجانبية والبطاقات
    val surface2: Color,      // الأزرار العادية
    val accent: Color,        // اللون الرئيسي (الشعار، المحدد، شريط التقدم)
    val onAccent: Color,      // النص فوق accent
    val textMain: Color,
    val textDim: Color,
    val radius: Dp,           // زوايا البطاقات
    val pillButtons: Boolean, // أزرار كبسولة (شاهد) أو مستطيلة (نتفلكس)
    val nav: Nav,
    /** أسلوب السينما: زجاج وظلال وخلفية ضبابية وحركة ناعمة */
    val glass: Boolean = false,
) {
    enum class Nav { SIDE, TOP }
    enum class Decor { NONE }

    // للتوافق مع الشاشات القديمة (كلها ألوان سادة الحين)
    val backgroundTop: Color get() = background
    val glow: Color get() = accent
    val accent2: Color get() = accent
    val decor: Decor get() = Decor.NONE
}

object AppThemes {
    val cinema = AppTheme(
        id = "cinema", name = "سينما",
        background = Color(0xFF0A0A0E), surface = Color(0xF01B1B21), surface2 = Color(0x2EFFFFFF),
        accent = Color(0xFFF5F5F7), onAccent = Color(0xFF0A0A0E),
        textMain = Color(0xFFFFFFFF), textDim = Color(0xFF9C9CA6),
        radius = 14.dp, pillButtons = true, nav = AppTheme.Nav.TOP, glass = true,
    )
    /** "شاهد" القديم → صار سينما (نخلي الاسم عشان الشاشات اللي تستخدمه) */
    val shahid: AppTheme get() = cinema
    val netflix = AppTheme(
        id = "netflix", name = "نتفلكس",
        background = Color(0xFF141414), surface = Color(0xFF1F1F1F), surface2 = Color(0xFF333333),
        accent = Color(0xFFE50914), onAccent = Color(0xFFFFFFFF),
        textMain = Color(0xFFFFFFFF), textDim = Color(0xFFB3B3B3),
        radius = 4.dp, pillButtons = false, nav = AppTheme.Nav.TOP,
    )
    val all = listOf(cinema, netflix)

    var current by mutableStateOf(cinema)
        private set

    private var prefs: android.content.SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.getSharedPreferences("theme", Context.MODE_PRIVATE)
        current = byId(prefs?.getString("id", null)) ?: cinema
    }

    /** الثيمات القديمة (shahid/night/space/stream…) تصير "سينما" */
    fun byId(id: String?): AppTheme? = all.firstOrNull { it.id == id } ?: if (id.isNullOrBlank()) null else cinema

    /** يطبّق الثيم (ثيم الطفل ← ثيم الجهاز) ويحفظه لشاشة البداية الجاية */
    fun apply(id: String?) {
        val t = byId(id) ?: cinema
        if (t == current) return
        current = t
        prefs?.edit()?.putString("id", t.id)?.apply()
    }
}

// ------------------------------------------------------------------ الخط

val AppFont = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_bold, FontWeight.Bold),
    Font(R.font.tajawal_extrabold, FontWeight.ExtraBold),
    Font(R.font.tajawal_extrabold, FontWeight.Black),
)

val AppTypography: Typography = Typography().let { t ->
    fun TextStyle.f() = copy(fontFamily = AppFont)
    Typography(
        displayLarge = t.displayLarge.f(), displayMedium = t.displayMedium.f(), displaySmall = t.displaySmall.f(),
        headlineLarge = t.headlineLarge.f(), headlineMedium = t.headlineMedium.f(), headlineSmall = t.headlineSmall.f(),
        titleLarge = t.titleLarge.f(), titleMedium = t.titleMedium.f(), titleSmall = t.titleSmall.f(),
        bodyLarge = t.bodyLarge.f(), bodyMedium = t.bodyMedium.f(), bodySmall = t.bodySmall.f(),
        labelLarge = t.labelLarge.f(), labelMedium = t.labelMedium.f(), labelSmall = t.labelSmall.f(),
    )
}

// ------------------------------------------------------------------ الخلفية

/** خلفية الشاشات: سادة، وفي السينما تدرّج غامق ناعم (أفتح شوي فوق) */
fun DrawScope.drawThemeBackdrop(t: AppTheme) {
    if (t.glass) {
        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF1A1A22), t.background, Color(0xFF050507))))
    } else drawRect(t.background)
}
