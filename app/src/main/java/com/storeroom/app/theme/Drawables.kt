package com.storeroom.app.theme

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.RoundRectShape
import android.view.View

/**
 * Theme-aware drawables — the Android equivalents of the website's CSS
 * borders, shadows, washi tape and polaroid frames.
 */
object Drawables {

    /** Solid rounded fill (no stroke). */
    fun fill(ctx: Context, theme: AppTheme, fill: Int, radiusDp: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = Themed.dp(ctx, radiusDp).toFloat()
        }

    /** Rounded fill with a solid stroke of [border] colour. */
    fun card(ctx: Context, theme: AppTheme, fill: Int, border: Int, radiusDp: Float = theme.cardRadiusDp, strokeDp: Float = 1.5f): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = Themed.dp(ctx, radiusDp).toFloat()
            setStroke(Themed.dp(ctx, strokeDp), border)
        }

    /** Rounded fill with a dashed stroke (scrapbook containers / CLI dashed). */
    fun cardDashed(ctx: Context, theme: AppTheme, fill: Int, border: Int, radiusDp: Float): Drawable {
        val radius = Themed.dp(ctx, radiusDp).toFloat()
        val shape = ShapeDrawable(RoundRectShape(floatArrayOf(radius, radius, radius, radius, radius, radius, radius, radius, radius, radius), null, null))
        shape.paint.apply {
            color = fill
            style = Paint.Style.FILL
        }
        // Overlay dashed stroke via a custom drawable would need two shapes;
        // use GradientDrawable stroke for fill+border, dashes simulated by
        // caller with dashedOutline() foreground. Kept simple: solid here.
        return shape
    }

    /**
     * Dashed outline drawable (stroke only, transparent fill) — used as a
     * foreground on cards that need the scrapbook dashed look.
     */
    fun dashedStroke(ctx: Context, theme: AppTheme, color: Int, radiusDp: Float, strokeDp: Float = 1.5f): Drawable {
        return object : Drawable() {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                this.color = color
                strokeWidth = Themed.dp(ctx, strokeDp).toFloat()
                pathEffect = DashPathEffect(floatArrayOf(10f, 7f), 0f)
            }
            override fun draw(canvas: Canvas) {
                val r = bounds
                val rad = Themed.dp(ctx, radiusDp).toFloat()
                val inset = paint.strokeWidth / 2f
                canvas.drawRoundRect(
                    RectF(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset),
                    rad, rad, paint
                )
            }
            override fun setAlpha(alpha: Int) { paint.alpha = alpha }
            override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
            override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
        }
    }

    /** Vertical gradient fill (top → bottom), like the website gradients. */
    fun verticalGradient(ctx: Context, radiusDp: Float, top: Int, bottom: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = Themed.dp(ctx, radiusDp).toFloat()
        }

    /** Diagonal (135°) gradient fill. */
    fun diagonalGradient(ctx: Context, radiusDp: Float, start: Int, end: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = Themed.dp(ctx, radiusDp).toFloat()
        }

    /**
     * Washi tape strip: a short rounded bar with diagonal stripes.
     * Rendered into [view] via a custom drawable background.
     */
    fun washiTape(ctx: Context, colorA: Int, colorB: Int): Drawable {
        return object : Drawable() {
            private val paintA = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorA }
            private val paintB = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorB }
            override fun draw(canvas: Canvas) {
                val r = bounds
                canvas.save()
                val path = Path().apply {
                    addRoundRect(RectF(r), 6f, 6f, Path.Direction.CW)
                }
                canvas.clipPath(path)
                canvas.drawRect(r, paintB)
                val stripe = Themed.dp(ctx, 7f).toFloat()
                var x = (r.left - r.height()).toFloat()
                while (x < r.right + r.height()) {
                    val p = Path().apply {
                        moveTo(x, r.bottom.toFloat())
                        lineTo(x + stripe, r.bottom.toFloat())
                        lineTo(x + stripe + r.height(), r.top.toFloat())
                        lineTo(x + r.height(), r.top.toFloat())
                        close()
                    }
                    canvas.drawPath(p, paintA)
                    x += stripe * 2f
                }
                canvas.restore()
            }
            override fun setAlpha(alpha: Int) { paintA.alpha = alpha; paintB.alpha = alpha }
            override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
                paintA.colorFilter = colorFilter; paintB.colorFilter = colorFilter
            }
            override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
        }
    }

    /** Inflates the polaroid white frame: white background + inner padding is
     *  handled by the caller (cell padding). This returns the white frame bg. */
    fun polaroidFrame(ctx: Context, theme: AppTheme): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(0xFFFFFFFF.toInt())
            cornerRadius = Themed.dp(ctx, 4f).toFloat()
            setStroke(1, theme.border)
        }

    /** Applies a dashed-stroke foreground to [view] (API 23+ foreground). */
    fun applyDashedForeground(view: View, ctx: Context, theme: AppTheme, color: Int, radiusDp: Float) {
        view.foreground = dashedStroke(ctx, theme, color, radiusDp)
    }
}
