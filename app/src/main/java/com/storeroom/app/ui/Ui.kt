package com.storeroom.app.ui

import android.content.Context
import android.graphics.Color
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

object Ui {
    fun color(ctx: Context, res: Int): Int = ContextCompat.getColor(ctx, res)

    fun dp(ctx: Context, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics).toInt()

    fun toast(ctx: Context, msg: String) =
        Toast.makeText(ctx.applicationContext, msg, Toast.LENGTH_SHORT).show()

    fun rounded(ctx: Context, fill: Int, radiusDp: Float): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(ctx, radiusDp).toFloat()
        }

    fun pill(ctx: Context, text: String, primary: Boolean): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 13f
        setTextColor(if (primary) Color.WHITE else color(ctx, R.color.accent))
        gravity = Gravity.CENTER
        setPadding(dp(ctx, 16f), dp(ctx, 10f), dp(ctx, 16f), dp(ctx, 10f))
        background = rounded(ctx, if (primary) color(ctx, R.color.accent) else color(ctx, R.color.accent_soft), 50f)
        isClickable = true
        isFocusable = true
    }

    fun label(ctx: Context, text: String, size: Float = 13f, colorRes: Int = R.color.ink_soft): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = size
            setTextColor(color(ctx, colorRes))
        }

    fun title(ctx: Context, text: String, size: Float = 22f): TextView = TextView(ctx).apply {
        this.text = text
        textSize = size
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setTextColor(color(ctx, R.color.ink))
    }

    fun matchWrap(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    fun spacer(ctx: Context, hDp: Float): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, hDp))
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB")
        var v = bytes / 1024.0
        var i = 0
        while (v >= 1024 && i < units.lastIndex) { v /= 1024.0; i++ }
        return String.format("%.1f %s", v, units[i])
    }
}
