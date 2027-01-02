/*
 * SPDX-FileCopyrightText: 2027 CandyOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.shared.clocks.candy

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The CandyOS clock: heavy digits, hours and minutes in two colors.
 *
 * The large face stacks the minutes under the hours, a step to the right. On the always-on display
 * the solid digits thin out to their outline, which lights far fewer pixels. A digit that changes
 * drops in on a spring while the old one leaves.
 */
class CandyClockView(context: Context, private val isLarge: Boolean) : View(context) {
    /** One digit place. [previous] is only drawn while [change] runs from 0 to 1. */
    private class Cell {
        var text = ""
        var previous = ""
        var change = 1f
        var animator: ValueAnimator? = null
    }

    private val cells = Array(4) { Cell() }
    private val glyphs = mutableMapOf<String, Path>()
    private val scratch = RectF()

    private val textPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.create(FONT_FAMILY, Typeface.NORMAL), 700, false)
            textSize = DEFAULT_TEXT_SIZE_DP * resources.displayMetrics.density
        }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val linePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }
    private val captionPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.create(FONT_FAMILY, Typeface.NORMAL), 600, false)
            textSize = CAPTION_TEXT_SIZE_SP * resources.displayMetrics.scaledDensity
        }

    private var digitWidth = 0f
    private var digitHeight = 0f

    private var hourColor = 0
    private var minuteColor = 0
    private var aodColor = 0

    private var hop = 1f
    private var hopAnimator: ValueAnimator? = null

    /** How far into the always-on display the clock is, from 0 to 1. */
    var dozeFraction = 0f
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** A short line under the large face, or null. */
    var caption: String? = null
        set(value) {
            if (field == value) return
            val hadCaption = field != null
            field = value
            if (hadCaption != (value != null)) requestLayout()
            invalidate()
        }

    init {
        measureDigits()
    }

    fun setColors(hour: Int, minute: Int, aod: Int) {
        hourColor = hour
        minuteColor = minute
        aodColor = aod
        invalidate()
    }

    fun setTextSize(sizePx: Float) {
        if (sizePx <= 0f || textPaint.textSize == sizePx) return
        textPaint.textSize = sizePx
        measureDigits()
        requestLayout()
        invalidate()
    }

    /** Shows [hours] and [minutes], each of two digits in any script. */
    fun setTime(hours: String, minutes: String) {
        val digits = hours.toDigits() + minutes.toDigits()
        for (i in cells.indices) {
            val cell = cells[i]
            val text = digits[i]
            if (cell.text == text) continue
            cell.animator?.cancel()
            cell.previous = cell.text
            cell.text = text
            if (cell.previous.isEmpty() || !isShown || dozeFraction > 0f) {
                cell.change = 1f
            } else {
                cell.change = 0f
                cell.animator =
                    animate(CHANGE_DURATION_MS, delay = (cells.size - 1 - i) * 60L) {
                        cell.change = it
                    }
            }
        }
        invalidate()
    }

    /** Sends a hop through the digits, for a tap or a charger. */
    fun hop() {
        if (dozeFraction >= 1f || !isShown) return
        hopAnimator?.cancel()
        hopAnimator = animate(HOP_DURATION_MS) { hop = it }
    }

    private fun animate(duration: Long, delay: Long = 0L, onUpdate: (Float) -> Unit) =
        ValueAnimator.ofFloat(0f, 1f).apply {
            this.duration = duration
            startDelay = delay
            interpolator = LinearInterpolator()
            addUpdateListener {
                onUpdate(it.animatedValue as Float)
                invalidate()
            }
            start()
        }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cells.forEach {
            it.animator?.cancel()
            it.change = 1f
        }
        hopAnimator?.cancel()
        hop = 1f
    }

    private fun measureDigits() {
        glyphs.clear()
        digitWidth = 0f
        for (digit in '0'..'9') {
            digitWidth = max(digitWidth, textPaint.measureText(digit.toString()))
        }
        glyph("0").computeBounds(scratch, true)
        digitHeight = scratch.height()
        linePaint.strokeWidth =
            max(textPaint.textSize * 0.014f, 1.5f * resources.displayMetrics.density)
    }

    /** The outline of a digit, with its baseline at zero and centered around zero. */
    private fun glyph(text: String): Path =
        glyphs.getOrPut(text) {
            Path().also {
                textPaint.getTextPath(
                    text,
                    0,
                    text.length,
                    -textPaint.measureText(text) / 2f,
                    0f,
                    it,
                )
            }
        }

    private val step: Float
        get() = if (isLarge) digitWidth * 0.34f else 0f

    private val rowGap: Float
        get() = digitHeight * 0.13f

    private val captionHeight: Float
        get() = if (isLarge && caption != null) captionPaint.textSize * 2.1f else 0f

    private fun contentWidth(): Float =
        if (isLarge) digitWidth * 2 + step else digitWidth * 4 + digitWidth * SMALL_GAP

    private fun contentHeight(): Float =
        if (isLarge) digitHeight * 2 + rowGap + captionHeight else digitHeight

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Room for the outline and for a spring that passes its end.
        val margin = (digitHeight * MARGIN * 2).roundToInt()
        setMeasuredDimension(
            resolveSize(contentWidth().roundToInt() + margin, widthMeasureSpec),
            resolveSize(contentHeight().roundToInt() + margin, heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        val contentWidth = contentWidth()
        val contentHeight = contentHeight()
        if (contentWidth <= 0f || contentHeight <= 0f) return
        val margin = digitHeight * MARGIN
        val scale =
            min(
                1f,
                min(width / (contentWidth + margin * 2), height / (contentHeight + margin * 2)),
            )

        canvas.save()
        // The small face lines up with the start edge, the large one is centered.
        val left =
            when {
                isLarge -> (width - contentWidth * scale) / 2f
                layoutDirection == LAYOUT_DIRECTION_RTL -> width - contentWidth * scale
                else -> 0f
            }
        canvas.translate(left, (height - contentHeight * scale) / 2f)
        canvas.scale(scale, scale)

        for (i in cells.indices) {
            val isMinute = i >= 2
            val column = i % 2
            val x: Float
            val baseline: Float
            if (isLarge) {
                x = digitWidth * (column + 0.5f) + if (isMinute) step else 0f
                baseline = if (isMinute) digitHeight * 2 + rowGap else digitHeight
            } else {
                x = digitWidth * (i + 0.5f) + if (isMinute) digitWidth * SMALL_GAP else 0f
                baseline = digitHeight
            }
            val color = if (isMinute) minuteColor else hourColor
            drawCell(canvas, cells[i], x, baseline + hopOffset(i), color)
        }

        caption?.let {
            if (isLarge) {
                captionPaint.color = mix(hourColor, aodColor, dozeFraction)
                captionPaint.alpha = (255 * (0.85f - 0.25f * dozeFraction)).roundToInt()
                canvas.drawText(
                    it,
                    (contentWidth - captionPaint.measureText(it)) / 2f,
                    contentHeight - captionPaint.textSize * 0.2f,
                    captionPaint,
                )
            }
        }
        canvas.restore()
    }

    private fun drawCell(canvas: Canvas, cell: Cell, x: Float, baseline: Float, color: Int) {
        if (cell.change < 1f && cell.previous.isNotEmpty()) {
            // Gone by 40 percent of the way, before the new digit is at its place.
            val leaving = min(cell.change / 0.4f, 1f)
            drawDigit(
                canvas,
                cell.previous,
                x,
                baseline + digitHeight * 0.3f * leaving * leaving,
                color,
                1f - leaving,
            )
        }
        val arrived = settle(cell.change)
        drawDigit(
            canvas,
            cell.text,
            x,
            baseline - digitHeight * 0.45f * (1f - arrived),
            color,
            min(cell.change / 0.3f, 1f),
        )
    }

    private fun drawDigit(
        canvas: Canvas,
        text: String,
        x: Float,
        baseline: Float,
        color: Int,
        alpha: Float,
    ) {
        if (text.isEmpty() || alpha <= 0f) return
        val path = glyph(text)
        canvas.save()
        canvas.translate(x, baseline)
        if (dozeFraction < 1f) {
            fillPaint.color = color
            fillPaint.alpha = (255 * alpha * (1f - dozeFraction)).roundToInt()
            canvas.drawPath(path, fillPaint)
        }
        if (dozeFraction > 0f) {
            linePaint.color = mix(color, aodColor, dozeFraction)
            linePaint.alpha = (255 * alpha * dozeFraction).roundToInt()
            canvas.drawPath(path, linePaint)
        }
        canvas.restore()
    }

    private fun hopOffset(index: Int): Float {
        if (hop >= 1f) return 0f
        val local = (hop - index * 0.14f) / 0.55f
        if (local <= 0f || local >= 1f) return 0f
        return -digitHeight * 0.09f * sin(local * PI.toFloat() * 2f) * (1f - local)
    }

    companion object {
        /** In the product partition. The platform falls back to its own font without it. */
        private const val FONT_FAMILY = "inter-display"
        private const val DEFAULT_TEXT_SIZE_DP = 86f
        private const val CAPTION_TEXT_SIZE_SP = 16f
        private const val CHANGE_DURATION_MS = 640L
        private const val HOP_DURATION_MS = 760L
        private const val SMALL_GAP = 0.22f
        private const val MARGIN = 0.06f

        /** A spring let go from rest, with time scaled so that it has settled at 1. */
        private fun settle(t: Float): Float {
            if (t >= 1f) return 1f
            return 1f - exp(-6.4f * t) * (cos(9f * t) + 0.71f * sin(9f * t))
        }

        /** Exactly two digits, whatever the script. */
        private fun String.toDigits(): List<String> {
            val digits = codePoints().toArray().map { String(Character.toChars(it)) }
            return when {
                digits.size >= 2 -> digits.takeLast(2)
                digits.size == 1 -> listOf("", digits[0])
                else -> listOf("", "")
            }
        }

        private fun mix(from: Int, to: Int, fraction: Float): Int {
            fun channel(shift: Int): Int {
                val a = (from ushr shift) and 0xFF
                val b = (to ushr shift) and 0xFF
                return (a + (b - a) * fraction).roundToInt() shl shift
            }
            return channel(24) or channel(16) or channel(8) or channel(0)
        }
    }
}
