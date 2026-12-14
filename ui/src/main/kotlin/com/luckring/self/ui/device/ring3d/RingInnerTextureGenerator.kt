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
 * Procedurally paints the 1024x256 inner clear-resin PCB texture matching the physical SmartRing:
 * dark smoked substrate, fine copper/gold circuit traces, silver-and-black magnetic charging puck,
 * golden optical photodiode chip, SMD capacitors, and glowing green PPG + red/IR SpO2 LEDs.
 */
object RingInnerTextureGenerator {

    fun generate(width: Int = 1024, height: Int = 256): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val w = width.toFloat()
        val h = height.toFloat()

        // 1. Deep smoked-resin dark PCB base
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                h,
                intArrayOf(
                    Color.rgb(12, 14, 18),
                    Color.rgb(24, 27, 32),
                    Color.rgb(28, 31, 36),
                    Color.rgb(22, 25, 30),
                    Color.rgb(10, 12, 16),
                ),
                floatArrayOf(0f, 0.22f, 0.5f, 0.78f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(0f, 0f, w, h, bgPaint)

        // 2. Micro-circuit horizontal & diagonal PCB traces
        val tracePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 72, 82, 92)
            strokeWidth = 2.2f
            style = Paint.Style.STROKE
        }
        val goldTracePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(135, 168, 140, 76)
            strokeWidth = 1.8f
            style = Paint.Style.STROKE
        }
        val rows = floatArrayOf(0.24f, 0.34f, 0.45f, 0.58f, 0.70f, 0.80f)
        rows.forEachIndexed { idx, frac ->
            val y = h * frac
            val p = if (idx % 2 == 0) tracePaint else goldTracePaint
            c.drawLine(0f, y, w, y, p)
        }
        for (i in 0 until 24) {
            val x = (i + 0.5f) * (w / 24f)
            c.drawLine(x, h * 0.22f, x + 18f, h * 0.45f, tracePaint)
            c.drawLine(x + 10f, h * 0.58f, x - 12f, h * 0.78f, goldTracePaint)
        }

        // 3. Tiny SMD resistors/capacitors & silver solder pads around the circumference
        val smdBody = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(52, 46, 38) }
        val smdPad = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(198, 204, 212) }
        val viaGold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(194, 162, 88) }
        for (i in 0 until 20) {
            val x = (i * 52f + 16f) % w
            val y = h * (if (i % 2 == 0) 0.30f else 0.68f)
            c.drawRoundRect(RectF(x, y, x + 18f, y + 10f), 2f, 2f, smdPad)
            c.drawRect(x + 4f, y + 1f, x + 14f, y + 9f, smdBody)
            c.drawCircle(x + 26f, y + 5f, 3.5f, viaGold)
        }

        // 4. Circular silver & black magnetic charging puck positioned on the camera-facing upper inner arc (u ~ 0.65)
        val puckX = w * 0.65f
        val puckY = h * 0.50f
        val puckR = h * 0.28f
        val puckRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                puckX - puckR,
                puckY - puckR,
                puckX + puckR,
                puckY + puckR,
                intArrayOf(Color.rgb(246, 250, 255), Color.rgb(174, 182, 192), Color.rgb(232, 238, 246)),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        val puckRingDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(18, 22, 28) }
        val puckInnerSilver = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(226, 232, 240) }
        c.drawCircle(puckX, puckY, puckR + 5f, puckRingDark)
        c.drawCircle(puckX, puckY, puckR, puckRim)
        c.drawCircle(puckX, puckY, puckR * 0.44f, puckRingDark)
        c.drawCircle(puckX, puckY, puckR * 0.18f, puckInnerSilver)

        // 5. Dual bright glowing emerald-green PPG LEDs (u ~ 0.76, dead-center visible in 3/4 hero view)
        drawLedGlow(c, w * 0.755f, h * 0.43f, 52f, Color.rgb(125, 255, 160), Color.rgb(22, 245, 92))
        drawLedGlow(c, w * 0.782f, h * 0.57f, 52f, Color.rgb(125, 255, 160), Color.rgb(22, 245, 92))

        // 6. Golden rectangular optical photodiode chip (u ~ 0.85)
        val chipX = w * 0.855f
        val chipY = h * 0.50f
        val chipW = 58f
        val chipH = 78f
        val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                chipX - chipW / 2,
                chipY - chipH / 2,
                chipX + chipW / 2,
                chipY + chipH / 2,
                Color.rgb(232, 200, 118),
                Color.rgb(162, 128, 56),
                Shader.TileMode.CLAMP,
            )
        }
        val chipFrame = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(28, 32, 38) }
        c.drawRoundRect(RectF(chipX - chipW / 2 - 5f, chipY - chipH / 2 - 5f, chipX + chipW / 2 + 5f, chipY + chipH / 2 + 5f), 8f, 8f, chipFrame)
        c.drawRoundRect(RectF(chipX - chipW / 2, chipY - chipH / 2, chipX + chipW / 2, chipY + chipH / 2), 5f, 5f, chipPaint)

        // 7. Dual subtle warm-red / IR SpO2 LEDs (u ~ 0.92)
        drawLedGlow(c, w * 0.915f, h * 0.46f, 36f, Color.rgb(255, 120, 102), Color.rgb(238, 42, 36))
        drawLedGlow(c, w * 0.938f, h * 0.56f, 32f, Color.rgb(255, 120, 102), Color.rgb(218, 34, 30))

        // 8. Secondary microcontroller IC on opposite arc (u ~ 0.25)
        val icX = w * 0.25f
        val icY = h * 0.50f
        val icPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 34, 40) }
        val icBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(120, 128, 138)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        c.drawRoundRect(RectF(icX - 42f, icY - 34f, icX + 42f, icY + 34f), 6f, 6f, icPaint)
        c.drawRoundRect(RectF(icX - 42f, icY - 34f, icX + 42f, icY + 34f), 6f, 6f, icBorder)

        // 9. Top & bottom smoked resin depth vignette
        val topShade = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h * 0.18f, Color.argb(180, 4, 6, 8), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        val botShade = Paint().apply {
            shader = LinearGradient(0f, h * 0.82f, 0f, h, Color.TRANSPARENT, Color.argb(180, 4, 6, 8), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w, h * 0.18f, topShade)
        c.drawRect(0f, h * 0.82f, w, h, botShade)

        return bmp
    }

    private fun drawLedGlow(canvas: Canvas, cx: Float, cy: Float, radius: Float, coreColor: Int, haloColor: Int) {
        val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(
                    Color.argb(240, Color.red(coreColor), Color.green(coreColor), Color.blue(coreColor)),
                    Color.argb(150, Color.red(haloColor), Color.green(haloColor), Color.blue(haloColor)),
                    Color.argb(0, Color.red(haloColor), Color.green(haloColor), Color.blue(haloColor)),
                ),
                floatArrayOf(0f, 0.35f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, radius, halo)
        val core = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(235, 255, 240) }
        canvas.drawCircle(cx, cy, radius * 0.16f, core)
    }
}
