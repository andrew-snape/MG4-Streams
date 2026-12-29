package com.mg4.streams

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings

/**
 * SnapeOS's look. The colours are in `values/colors.xml` (light) and `values-night/colors.xml`
 * (dark); this follows the light or dark look SnapeOS is showing, which it publishes in Android's
 * global settings. Without SnapeOS: dark.
 */
object SnapeLook {
    /** SnapeOS's look: "background,accent,light,…" with light 1 or 0. */
    private const val KEY = "mg4dash_theme"
    val uri: Uri get() = Settings.Global.getUriFor(KEY)

    fun isLight(context: Context): Boolean = parseLight(
        runCatching { Settings.Global.getString(context.contentResolver, KEY) }.getOrNull(),
    )

    internal fun parseLight(published: String?): Boolean = published?.split(',')?.getOrNull(2)?.trim() == "1"

    /** The look [context]'s resources are using. */
    fun shownLight(context: Context): Boolean =
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES

    /** Call from attachBaseContext: makes the activity use the light or dark resources. */
    fun attach(activity: Activity, base: Context) {
        val night = if (isLight(base)) Configuration.UI_MODE_NIGHT_NO else Configuration.UI_MODE_NIGHT_YES
        val type = base.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()
        activity.applyOverrideConfiguration(Configuration().apply {
            fontScale = 0f // not overridden
            uiMode = night or type
        })
    }
}

/**
 * The glow behind the cards, as on SnapeOS's home. Painted once at a quarter of the size and
 * stretched, so the head unit doesn't work out three gradients on every frame.
 */
class GlowBackground(context: Context) : Drawable() {
    private class Glow(val x: Float, val y: Float, val radius: Float, val color: Int)

    private val base = context.getColor(R.color.bg)
    private val glows = listOf(
        Glow(0.05f, 0f, 0.36f, context.getColor(R.color.glow_blue)),
        Glow(0.38f, 1.2f, 0.38f, context.getColor(R.color.glow_purple)),
        Glow(0.78f, 1.1f, 0.34f, context.getColor(R.color.glow_orange)),
    )
    private val stretch = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private var painted: Bitmap? = null

    override fun onBoundsChange(bounds: Rect) {
        val w = bounds.width() / SHRINK
        val h = bounds.height() / SHRINK
        if (w <= 0 || h <= 0) return
        if (painted?.width == w && painted?.height == h) return
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(base)
        val paint = Paint(Paint.DITHER_FLAG)
        for (g in glows) {
            paint.shader = RadialGradient(g.x * w, g.y * h, g.radius * w, g.color, g.color and 0x00FFFFFF, Shader.TileMode.CLAMP)
            canvas.drawPaint(paint)
        }
        painted = bitmap
    }

    override fun draw(canvas: Canvas) {
        painted?.let { canvas.drawBitmap(it, null, bounds, stretch) }
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE

    private companion object {
        const val SHRINK = 4
    }
}
