package com.sonylut.studio

import android.graphics.Bitmap
import android.graphics.Matrix
import kotlin.math.*

/** Non-destructive edit recipe. Values are kept independent from LUT selection. */
data class EditSettings(
    val exposureEv: Float = 0f,
    val contrast: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val whites: Float = 0f,
    val blacks: Float = 0f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val vibrance: Float = 0f,
    val saturation: Float = 0f,
    val masterCurve: Float = 0f,
    val redCurve: Float = 0f,
    val greenCurve: Float = 0f,
    val blueCurve: Float = 0f,
    val shadowHue: Float = 220f,
    val shadowAmount: Float = 0f,
    val midHue: Float = 35f,
    val midAmount: Float = 0f,
    val highlightHue: Float = 45f,
    val highlightAmount: Float = 0f,
    val rotation: Int = 0,
    val cropRatio: String = "原图"
) {
    fun isNeutral(): Boolean = this == EditSettings()
}

/** Float32 pixel pipeline. LUT is deliberately optional: null means edit-only. */
object PhotoEditor {
    fun apply(source: Bitmap, settings: EditSettings, lut: CubeLutInfo? = null, lutIntensity: Float = 1f,
              onRow: ((Int, Int) -> Unit)? = null): Bitmap {
        val width = source.width; val height = source.height
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val row = IntArray(width)
        val rgb = FloatArray(3)
        val mapped = FloatArray(3)
        for (y in 0 until height) {
            source.getPixels(row, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                val c = row[x]
                rgb[0] = srgbToLinear(((c ushr 16) and 255) / 255f)
                rgb[1] = srgbToLinear(((c ushr 8) and 255) / 255f)
                rgb[2] = srgbToLinear((c and 255) / 255f)
                adjust(rgb, settings)
                var r = linearToSrgb(rgb[0]).coerceIn(0f, 1f)
                var g = linearToSrgb(rgb[1]).coerceIn(0f, 1f)
                var b = linearToSrgb(rgb[2]).coerceIn(0f, 1f)
                if (lut != null && lutIntensity > 0f) {
                    TetrahedralLutProcessor.mapPixel(r, g, b, lut, lutIntensity, mapped)
                    r = mapped[0]; g = mapped[1]; b = mapped[2]
                }
                row[x] = (c and -0x1000000) or (to8(r) shl 16) or (to8(g) shl 8) or to8(b)
            }
            out.setPixels(row, 0, width, 0, y, width, 1)
            onRow?.invoke(y + 1, height)
        }
        return transformCrop(out, settings)
    }

    private fun adjust(v: FloatArray, s: EditSettings) {
        val exposure = 2.0.pow(s.exposureEv.toDouble()).toFloat()
        for (i in 0..2) v[i] *= exposure
        // White balance in linear-light RGB; conservative multipliers avoid extreme channel clipping.
        val t = (s.temperature / 100f).coerceIn(-1f, 1f)
        val ti = (s.tint / 100f).coerceIn(-1f, 1f)
        v[0] *= 1f + .22f * t - .08f * ti
        v[1] *= 1f + .04f * ti
        v[2] *= 1f - .22f * t - .08f * ti
        for (i in 0..2) {
            val x = v[i].coerceIn(0f, 1f)
            val shadow = (1f - x).pow(2f) * (s.shadows / 100f) * .65f
            val highlight = x.pow(2f) * (s.highlights / 100f) * .65f
            val white = x.pow(4f) * (s.whites / 100f) * .35f
            val black = (1f - x).pow(4f) * (s.blacks / 100f) * .35f
            var y = x + shadow + highlight + white - black
            y = ((y - .5f) * (1f + s.contrast / 100f)).plus(.5f)
            y = y.coerceIn(0f, 1f)
            y = (y + s.masterCurve / 100f * (y * (1f - y) * 2f)).coerceIn(0f, 1f)
            val channelCurve = when (i) { 0 -> s.redCurve; 1 -> s.greenCurve; else -> s.blueCurve }
            v[i] = (y + channelCurve / 100f * (y * (1f - y) * 2f)).coerceIn(0f, 1f)
        }
        // Split-toning approximation, weighted by luminance zones.
        val lum = .2126f*v[0] + .7152f*v[1] + .0722f*v[2]
        applyColorGrade(v, s.shadowHue, s.shadowAmount, (1f-lum).coerceIn(0f,1f).pow(2f))
        applyColorGrade(v, s.midHue, s.midAmount, (1f-abs(lum-.5f)*2f).coerceIn(0f,1f))
        applyColorGrade(v, s.highlightHue, s.highlightAmount, lum.coerceIn(0f,1f).pow(2f))
        val maxC = max(v[0], max(v[1],v[2])); val minC = min(v[0], min(v[1],v[2]))
        val chroma = maxC-minC
        val vibrance = 1f + (s.vibrance/100f) * (1f-chroma).coerceIn(0f,1f) * .9f
        val saturation = 1f + s.saturation/100f
        val gray = .2126f*v[0]+.7152f*v[1]+.0722f*v[2]
        for (i in 0..2) v[i] = (gray + (v[i]-gray)*vibrance*saturation).coerceIn(0f,1f)
    }

    private fun applyColorGrade(rgb: FloatArray, hue: Float, amount: Float, weight: Float) {
        if (amount == 0f || weight <= 0f) return
        val h = ((hue % 360f) + 360f) % 360f / 60f
        val x = 1f - abs(h % 2f - 1f)
        val color = when (h.toInt()) { 0 -> floatArrayOf(1f,x,0f); 1 -> floatArrayOf(x,1f,0f); 2 -> floatArrayOf(0f,1f,x); 3 -> floatArrayOf(0f,x,1f); 4 -> floatArrayOf(x,0f,1f); else -> floatArrayOf(1f,0f,x) }
        val a = amount/100f * weight * .12f
        for (i in 0..2) rgb[i] = (rgb[i] + (color[i]-.5f)*a).coerceIn(0f,1f)
    }

    private fun transformCrop(bitmap: Bitmap, s: EditSettings): Bitmap {
        var current = bitmap
        val rotation = ((s.rotation % 360) + 360) % 360
        if (rotation != 0) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = Bitmap.createBitmap(current, 0, 0, current.width, current.height, matrix, true)
            if (rotated !== current) current.recycle()
            current = rotated
        }
        val ratio = when (s.cropRatio) { "1:1" -> 1f; "4:3" -> 4f/3f; "3:2" -> 1.5f; "16:9" -> 16f/9f; "9:16" -> 9f/16f; else -> 0f }
        if (ratio <= 0f) return current
        val sourceRatio = current.width.toFloat()/current.height
        val w: Int; val h: Int
        if (sourceRatio > ratio) { h=current.height; w=(h*ratio).roundToInt().coerceIn(1,current.width) }
        else { w=current.width; h=(w/ratio).roundToInt().coerceIn(1,current.height) }
        val cropped = Bitmap.createBitmap(current, (current.width-w)/2, (current.height-h)/2, w, h)
        if (cropped !== current) current.recycle()
        return cropped
    }
    private fun srgbToLinear(c: Float) = if (c <= .04045f) c/12.92f else ((c+.055f)/1.055f).pow(2.4f)
    private fun linearToSrgb(c: Float) = if (c <= .0031308f) c*12.92f else 1.055f*c.coerceAtLeast(0f).pow(1f/2.4f)-.055f
    private fun to8(v: Float) = (v.coerceIn(0f,1f)*255f+.5f).toInt().coerceIn(0,255)
}
