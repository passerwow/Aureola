package com.luckring.self.ui.device.ring3d

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/**
 * Procedurally paints the 2048x256 (8:1) inner clear-resin PCB texture matching the physical
 * SmartRing inner wall aspect ratio (~8.30:1), with exact horizontal aspect correction so every
 * circular component (magnetic puck, vias, sapphire LED wells) projects to a true 1:1 circle.
 * LED illumination is intentionally NOT baked into this texture — live intermittent green/red
 * optical blinks are computed in the OpenGL fragment shader.
 */
object RingInnerTextureGenerator {

    fun generate(width: Int = 2048, height: Int = 256): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val w = width.toFloat()
        val h = height.toFloat()
        // Exact horizontal compensation so a radius rPx in Y maps to an identical physical radius in X.
        val uScale = (w / h) / Ring3DMesh.INNER_ASPECT_RATIO

        fun drawTrueCircle(cx: Float, cy: Float, rPx: Float, paint: Paint) {
            val rx = rPx * uScale
            c.drawOval(RectF(cx - rx, cy - rPx, cx + rx, cy + rPx), paint)
        }

        // 1. Deep smoked-resin dark PCB substrate
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                h,
                intArrayOf(
                    Color.rgb(9, 11, 15),
                    Color.rgb(20, 23, 28),
                    Color.rgb(25, 29, 35),
                    Color.rgb(19, 22, 27),
                    Color.rgb(8, 10, 14),
                ),
                floatArrayOf(0f, 0.22f, 0.5f, 0.78f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(0f, 0f, w, h, bgPaint)

        // 2. Micro-circuit horizontal & diagonal PCB traces
        val tracePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(128, 70, 82, 94)
            strokeWidth = 2.0f
            style = Paint.Style.STROKE
        }
        val goldTracePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(145, 174, 146, 80)
            strokeWidth = 1.6f
            style = Paint.Style.STROKE
        }
        val rows = floatArrayOf(0.24f, 0.34f, 0.45f, 0.58f, 0.70f, 0.80f)
        rows.forEachIndexed { idx, frac ->
            val y = h * frac
            val p = if (idx % 2 == 0) tracePaint else goldTracePaint
            c.drawLine(0f, y, w, y, p)
        }
        for (i in 0 until 40) {
            val x = (i + 0.5f) * (w / 40f)
            c.drawLine(x, h * 0.22f, x + 20f * uScale, h * 0.45f, tracePaint)
            c.drawLine(x + 12f * uScale, h * 0.58f, x - 14f * uScale, h * 0.78f, goldTracePaint)
        }

        // 3. Tiny SMD resistors/capacitors & gold vias around the circumference
        val smdBody = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(48, 42, 34) }
        val smdPad = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(196, 204, 214) }
        val viaGold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(198, 166, 92) }
        val viaHole = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(14, 16, 20) }
        for (i in 0 until 32) {
            val x = (i * 64f + 22f) % w
            val y = h * (if (i % 2 == 0) 0.29f else 0.69f)
            val sw = 18f * uScale
            c.drawRoundRect(RectF(x, y, x + sw, y + 10f), 2f, 2f, smdPad)
            c.drawRect(x + 4f * uScale, y + 1f, x + sw - 4f * uScale, y + 9f, smdBody)
            drawTrueCircle(x + sw + 10f * uScale, y + 5f, 4.2f, viaGold)
            drawTrueCircle(x + sw + 10f * uScale, y + 5f, 1.8f, viaHole)
        }

        // 4. Precision circular machined silver-and-black magnetic charging puck (u = 0.65)
        val puckX = w * 0.65f
        val puckY = h * 0.50f
        val puckR = h * 0.27f
        val puckShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                puckX,
                puckY,
                puckR + 12f,
                intArrayOf(Color.argb(220, 6, 8, 12), Color.argb(0, 6, 8, 12)),
                floatArrayOf(0.70f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        val puckRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                puckX - puckR * uScale,
                puckY - puckR,
                puckX + puckR * uScale,
                puckY + puckR,
                intArrayOf(Color.rgb(246, 250, 255), Color.rgb(154, 164, 178), Color.rgb(232, 238, 246)),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        val puckBevelDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(16, 20, 26) }
        val puckInnerSilver = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(224, 232, 242) }
        drawTrueCircle(puckX, puckY, puckR + 11f, puckShadow)
        drawTrueCircle(puckX, puckY, puckR + 4f, puckBevelDark)
        drawTrueCircle(puckX, puckY, puckR, puckRim)
        drawTrueCircle(puckX, puckY, puckR * 0.52f, puckBevelDark)
        drawTrueCircle(puckX, puckY, puckR * 0.22f, puckInnerSilver)

        // 5. Dark recessed sapphire optical wells for dual Green PPG LEDs (u ~ 0.768)
        drawOpticalLedWell(c, w * 0.758f, h * 0.43f, 20f, uScale, Color.rgb(18, 52, 32))
        drawOpticalLedWell(c, w * 0.778f, h * 0.57f, 20f, uScale, Color.rgb(18, 52, 32))

        // 6. Golden rectangular optical photodiode chip with dark recessed frame (u = 0.855)
        val chipX = w * 0.855f
        val chipY = h * 0.50f
        val chipW = 68f * uScale
        val chipH = 82f
        val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                chipX - chipW / 2,
                chipY - chipH / 2,
                chipX + chipW / 2,
                chipY + chipH / 2,
                Color.rgb(236, 204, 122),
                Color.rgb(152, 118, 48),
                Shader.TileMode.CLAMP,
            )
        }
        val chipFrame = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(18, 22, 28) }
        val chipGrid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(110, 92, 68, 22)
            strokeWidth = 1.5f
        }
        c.drawRoundRect(
            RectF(chipX - chipW / 2 - 7f * uScale, chipY - chipH / 2 - 7f, chipX + chipW / 2 + 7f * uScale, chipY + chipH / 2 + 7f),
            10f,
            10f,
            chipFrame,
        )
        c.drawRoundRect(RectF(chipX - chipW / 2, chipY - chipH / 2, chipX + chipW / 2, chipY + chipH / 2), 6f, 6f, chipPaint)
        c.drawLine(chipX, chipY - chipH * 0.42f, chipX, chipY + chipH * 0.42f, chipGrid)
        c.drawLine(chipX - chipW * 0.42f, chipY, chipX + chipW * 0.42f, chipY, chipGrid)

        // 7. Dark recessed sapphire optical wells for dual Red/IR SpO2 LEDs (u ~ 0.925)
        drawOpticalLedWell(c, w * 0.918f, h * 0.45f, 17f, uScale, Color.rgb(56, 18, 20))
        drawOpticalLedWell(c, w * 0.932f, h * 0.56f, 15f, uScale, Color.rgb(56, 18, 20))

        // 8. Secondary microcontroller IC on opposite arc (u = 0.25)
        val icX = w * 0.25f
        val icY = h * 0.50f
        val icW = 76f * uScale
        val icH = 66f
        val icPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(26, 30, 36) }
        val icBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(126, 134, 146)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        c.drawRoundRect(RectF(icX - icW / 2, icY - icH / 2, icX + icW / 2, icY + icH / 2), 6f, 6f, icPaint)
        c.drawRoundRect(RectF(icX - icW / 2, icY - icH / 2, icX + icW / 2, icY + icH / 2), 6f, 6f, icBorder)

        // 9. Top & bottom smoked resin depth vignette
        val topShade = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h * 0.20f, Color.argb(195, 3, 5, 8), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        val botShade = Paint().apply {
            shader = LinearGradient(0f, h * 0.80f, 0f, h, Color.TRANSPARENT, Color.argb(195, 3, 5, 8), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w, h * 0.20f, topShade)
        c.drawRect(0f, h * 0.80f, w, h, botShade)

        return bmp
    }

    private fun drawOpticalLedWell(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        uScale: Float,
        tintColor: Int,
    ) {
        val rx = radius * uScale
        val bezel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(142, 152, 166) }
        val cavity = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(10, 12, 16) }
        val die = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tintColor }
        canvas.drawOval(RectF(cx - rx - 2.5f * uScale, cy - radius - 2.5f, cx + rx + 2.5f * uScale, cy + radius + 2.5f), bezel)
        canvas.drawOval(RectF(cx - rx, cy - radius, cx + rx, cy + radius), cavity)
        canvas.drawOval(RectF(cx - rx * 0.56f, cy - radius * 0.56f, cx + rx * 0.56f, cy + radius * 0.56f), die)
    }
}
