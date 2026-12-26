package com.storeroom.app.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.storeroom.app.R
import com.storeroom.app.theme.AppTheme
import com.storeroom.app.theme.Drawables
import com.storeroom.app.theme.Themed

/**
 * Shared view factories. Colours/type/radii come from the active theme
 * (see AppTheme) so both website looks are reproduced natively:
 *   CI  → square amber terminal buttons; Cute → pink gradient pills.
 */
object Ui {
    fun color(ctx: Context, res: Int): Int = ContextCompat.getColor(ctx, res)

    fun dp(ctx: Context, v: Float): Int = Themed.dp(ctx, v)

    fun toast(ctx: Context, msg: String) =
        Toast.makeText(ctx.applicationContext, msg, Toast.LENGTH_SHORT).show()

    /** Theme of the current screen (set from the signed-in username). */
    fun theme(): AppTheme = AppTheme.current

    /** Solid rounded fill (legacy helper kept for one-off fills). */
    fun rounded(ctx: Context, fill: Int, radiusDp: Float): GradientDrawable =
        Drawables.fill(ctx, theme(), fill, radiusDp)

    /** Card/surface background for the active theme. */
    fun cardBg(ctx: Context, theme: AppTheme = theme(), selected: Boolean = false): Drawable = when (theme) {
        AppTheme.CLI -> Drawables.card(ctx, theme,
            if (selected) theme.surfaceHover else theme.surface,
            if (selected) theme.accent else theme.border, theme.cardRadiusDp, 1f)
        AppTheme.CUTE -> Drawables.card(ctx, theme,
            if (selected) 0xFFFFFFFF.toInt() else theme.surface,
            if (selected) theme.accent else theme.border, theme.cardRadiusDp, 1.5f)
    }

    /** Small-title pill text (// … for CLI, ✿ … for Cute). */
    fun smallTitle(ctx: Context, text: String, theme: AppTheme = theme()): TextView = TextView(ctx).apply {
        this.text = Themed.smallTitlePrefix(theme) + text.uppercase()
        textSize = 11f
        letterSpacing = 0.18f
        when (theme) {
            AppTheme.CLI -> {
                setTextColor(theme.accent)
                Themed.styleText(this, theme, theme.accent, bold = false, sizeSp = 11f)
            }
            AppTheme.CUTE -> {
                setTextColor(theme.accentDeep)
                setPadding(dp(ctx, 11f), dp(ctx, 4f), dp(ctx, 11f), dp(ctx, 4f))
                background = Drawables.fill(ctx, theme, 0x52FFC8DE, 999f) // rgba(255,200,222,0.32)
                Themed.styleText(this, theme, theme.accentDeep, bold = true, sizeSp = 11f)
            }
        }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    /** Primary action button (+ Add …, Delete selected). */
    fun pill(ctx: Context, text: String, primary: Boolean, theme: AppTheme = theme()): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 13f
        gravity = Gravity.CENTER
        setPadding(dp(ctx, 16f), dp(ctx, 10f), dp(ctx, 16f), dp(ctx, 10f))
        isClickable = true
        isFocusable = true
        when (theme) {
            AppTheme.CLI -> {
                if (primary) {
                    setTextColor(theme.onAccent)
                    background = Drawables.card(ctx, theme, theme.accent, theme.accent, theme.buttonRadiusDp, 1f)
                } else {
                    setTextColor(theme.accent)
                    background = Drawables.card(ctx, theme, theme.bgElevated, theme.border, theme.buttonRadiusDp, 1f)
                }
                Themed.styleText(this, theme, currentTextColor, bold = true, sizeSp = 13f)
            }
            AppTheme.CUTE -> {
                if (primary) {
                    setTextColor(Color.WHITE)
                    background = Drawables.diagonalGradient(ctx, theme.buttonRadiusDp, 0xFFD85685.toInt(), 0xFFB53A66.toInt())
                } else {
                    setTextColor(theme.accentDeep)
                    background = Drawables.card(ctx, theme, 0xFFFFF0F6.toInt(), theme.border, theme.buttonRadiusDp, 1f)
                }
                Themed.styleText(this, theme, currentTextColor, bold = true, sizeSp = 13f)
            }
        }
    }

    fun label(ctx: Context, text: String, size: Float = 13f, colorRes: Int = R.color.ink_soft, theme: AppTheme = theme()): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = size
            val c = if (colorRes == R.color.ink_soft) theme.inkSoft else color(ctx, colorRes)
            setTextColor(c)
            Themed.styleText(this, theme, c, bold = false, sizeSp = size)
        }

    fun labelColor(ctx: Context, text: String, size: Float, color: Int, theme: AppTheme = theme(), bold: Boolean = false): TextView =
        TextView(ctx).apply {
            this.text = text
            setTextColor(color)
            Themed.styleText(this, theme, color, bold = bold, sizeSp = size)
        }

    /** Page heading (H1). CLI adds "> " prefix and " _" suffix like the site. */
    fun title(ctx: Context, text: String, size: Float = 22f, theme: AppTheme = theme()): TextView = TextView(ctx).apply {
        this.text = Themed.headingPrefix(theme) + text + Themed.headingSuffix(theme)
        setTextColor(theme.ink)
        Themed.styleText(this, theme, theme.ink, bold = true, sizeSp = size)
        letterSpacing = if (theme == AppTheme.CLI) -0.02f else 0f
    }

    fun matchWrap(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    fun spacer(ctx: Context, hDp: Float): View = Themed.spacer(ctx, hDp)

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB")
        var v = bytes / 1024.0
        var i = 0
        while (v >= 1024 && i < units.lastIndex) { v /= 1024.0; i++ }
        return String.format("%.1f %s", v, units[i])
    }
}
