package com.storeroom.app.theme

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.storeroom.app.R

/**
 * Store Room visual themes — pixel-faithful ports of the Our Space website.
 *
 * The website assigns a theme by username (php/theme.php):
 *   - "Murphyslaw"    → CLI terminal theme (css/cli-theme.css)
 *   - anyone else     → Cute Pastel Scrapbook theme (css/cute-theme.css)
 * This file mirrors that exactly: same colours, same radii, same type.
 *
 * Every screen reads [AppTheme.current] once in onCreateView and restyles
 * itself from it, so switching users (or logging back in as the other
 * person) recolours the whole app with no restart.
 */
enum class AppTheme(
    val id: String,
    /** window background */
    val bg: Int,
    /** elevated background (cards on bg) */
    val bgElevated: Int,
    /** card surface fill */
    val surface: Int,
    /** hover / pressed surface */
    val surfaceHover: Int,
    val ink: Int,
    val inkSoft: Int,
    val accent: Int,
    val accentDeep: Int,
    val accentSoft: Int,
    val border: Int,
    val borderStrong: Int,
    val placeholder: Int,
    val danger: Int,
    val dangerSoft: Int,
    /** true when system bars should be light icons on dark bg (CLI) */
    val darkBars: Boolean,
    /** card corner radius dp */
    val cardRadiusDp: Float,
    /** button corner radius dp (pill = 50) */
    val buttonRadiusDp: Float,
    /** input corner radius dp */
    val inputRadiusDp: Float,
    /** polaroid white frame thickness dp (Cute only, 0 = none) */
    val polaroidDp: Float,
    /** dashed borders (Cute scrapbook / CLI dashed containers) */
    val dashed: Boolean
) {
    CLI(
        id = "cli",
        bg = 0xFF0E0A07.toInt(),
        bgElevated = 0xFF16100B.toInt(),
        surface = 0xF018110C.toInt(),          // rgba(24,17,12,0.94) over bg
        surfaceHover = 0xF8221811.toInt(),
        ink = 0xFFF3E7DC.toInt(),
        inkSoft = 0xFFB0937B.toInt(),
        accent = 0xFFC68B59.toInt(),
        accentDeep = 0xFFDAA272.toInt(),
        accentSoft = 0x24C68B59,               // rgba(198,139,89,0.14)
        border = 0x47C68B59,                   // rgba(198,139,89,0.28)
        borderStrong = 0xADC68B59.toInt(),     // rgba(198,139,89,0.68)
        placeholder = 0xFF16100B.toInt(),
        danger = 0xFFFF6B81.toInt(),
        dangerSoft = 0x29FF6B81,               // rgba(255,107,129,0.16)
        darkBars = true,
        cardRadiusDp = 6f,
        buttonRadiusDp = 4f,
        inputRadiusDp = 4f,
        polaroidDp = 0f,
        dashed = true
    ),
    CUTE(
        id = "cute",
        bg = 0xFFFFF6FA.toInt(),
        bgElevated = 0xFFFFFFFF.toInt(),
        surface = 0xEFFFFFFF.toInt(),          // rgba(255,255,255,0.92)
        surfaceHover = 0xFFFFFFFF.toInt(),
        ink = 0xFF2B1D24.toInt(),
        inkSoft = 0xFF573E4B.toInt(),
        accent = 0xFFC94E7A.toInt(),
        accentDeep = 0xFF9C3158.toInt(),
        accentSoft = 0x3DFFB6D2.toInt(),       // rgba(255,182,210,0.24) ~solid over bg
        border = 0x38C94E7A,                   // rgba(201,78,122,0.22)
        borderStrong = 0x73C94E7A,             // rgba(201,78,122,0.45)
        placeholder = 0xFFFFF2F7.toInt(),
        danger = 0xFFC93458.toInt(),
        dangerSoft = 0xFFFFDCE5.toInt(),
        darkBars = false,
        cardRadiusDp = 18f,
        buttonRadiusDp = 50f,
        inputRadiusDp = 14f,
        polaroidDp = 5f,
        dashed = true
    );

    /** Primary (Add) button text colour. */
    val onAccent: Int get() = if (this == CLI) 0xFF120B06.toInt() else Color.WHITE

    companion object {
        /** Same rule as the website: Murphyslaw → CLI, everyone else → Cute. */
        fun forUsername(username: String?): AppTheme =
            if (username?.trim()?.equals("Murphyslaw", ignoreCase = true) == true) CLI else CUTE

        @Volatile
        var current: AppTheme = CUTE

        fun applyFor(username: String?) {
            current = forUsername(username)
        }
    }
}

/** Loads the bundled JetBrains Mono faces (CLI theme). */
object Fonts {
    private var monoRegular: Typeface? = null
    private var monoBold: Typeface? = null
    private var nunito: Typeface? = null

    fun mono(ctx: Context, bold: Boolean = false): Typeface {
        val cached = if (bold) monoBold else monoRegular
        if (cached != null) return cached
        val t = try {
            Typeface.createFromAsset(ctx.assets, if (bold) "fonts/jetbrains_mono_bold.ttf" else "fonts/jetbrains_mono_regular.ttf")
        } catch (e: Exception) {
            Typeface.MONOSPACE
        }
        if (bold) monoBold = t else monoRegular = t
        return t
    }

    fun nunito(ctx: Context): Typeface {
        if (nunito != null) return nunito!!
        val t = try {
            Typeface.createFromAsset(ctx.assets, "fonts/nunito_variable.ttf")
        } catch (e: Exception) {
            Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        nunito = t
        return t
    }

    /** Typeface matching the active theme + weight. On Android, synthetic bold
     *  is kept for Nunito (variable font defaults light without weight axis). */
    fun forTheme(ctx: Context, theme: AppTheme, bold: Boolean = false): Typeface = when (theme) {
        AppTheme.CLI -> mono(ctx, bold)
        AppTheme.CUTE -> nunito(ctx)
    }
}

/** Small helpers shared by every themed screen. */
object Themed {
    fun dp(ctx: Context, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics).toInt()

    /** Prefix used in small-titles: CLI "// ", Cute "✿ ". */
    fun smallTitlePrefix(theme: AppTheme): String = when (theme) {
        AppTheme.CLI -> "// "
        AppTheme.CUTE -> "✿ "
    }

    /** Heading prefix: CLI "> ", Cute none (keeps the emoji headings). */
    fun headingPrefix(theme: AppTheme): String = when (theme) {
        AppTheme.CLI -> "> "
        AppTheme.CUTE -> ""
    }

    fun headingSuffix(theme: AppTheme): String = when (theme) {
        AppTheme.CLI -> " _"
        AppTheme.CUTE -> ""
    }

    /** Brand text: CLI "$ Store Room", Cute "♡ Store Room". */
    fun brandText(theme: AppTheme): String = when (theme) {
        AppTheme.CLI -> "$ Store Room"
        AppTheme.CUTE -> "♡ Store Room"
    }

    /**
     * Applies [theme] typeface + colour to a TextView in place.
     * [bold] toggles weight (synthetic for Nunito variable font).
     */
    fun styleText(tv: TextView, theme: AppTheme, color: Int, bold: Boolean = false, sizeSp: Float? = null) {
        tv.setTextColor(color)
        if (sizeSp != null) tv.textSize = sizeSp
        tv.typeface = Fonts.forTheme(tv.context, theme, bold)
        tv.setTypeface(tv.typeface, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    fun matchWrap(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    /** Spacer view of [hDp] height. */
    fun spacer(ctx: Context, hDp: Float): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, hDp))
    }
}
