package com.example.service

import android.animation.AnimatorSet
import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.provider.Settings
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.ThresholdColorZone
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Minimal Dynamic-Island floating capsule with clean solid styling and hardware-efficient animations.
 * Completely Compose-free and zero allocations in onDraw.
 * Flags: FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE.
 */
class DynamicIslandPillView(context: Context) : View(context) {

    data class PillDisplayModel(
        val text: String,
        val progressRatio: Float,
        val zone: ThresholdColorZone,
        val isChatMode: Boolean,
        val isNudge: Boolean,
        val sizeScale: Float,
        val opacity: Float,
        val accentColor: Int = 0,
    )

    private var model = PillDisplayModel(
        text = "0 / 30",
        progressRatio = 0f,
        zone = ThresholdColorZone.MINT,
        isChatMode = false,
        isNudge = false,
        sizeScale = 1.0f,
        opacity = 0.95f,
    )

    private var lastText = ""
    private var animatedSweepRatio = 0f
    private var bounceScale = 1.0f
    private var animatedWidth = 0

    private var appearAnimator: AnimatorSet? = null
    private var sweepAnimator: ValueAnimator? = null
    private var bounceAnimator: ValueAnimator? = null
    private var widthAnimator: ValueAnimator? = null

    private val isLowRamDevice: Boolean = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am?.isLowRamDevice ?: false
    }.getOrDefault(false)

    private val spaceGroteskTypeface: Typeface =
        runCatching { ResourcesCompat.getFont(context, R.font.space_grotesk) }.getOrNull()
            ?: Typeface.DEFAULT_BOLD

    // Solid black capsule background (alpha ~0.92)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EB0F0F10")
        style = Paint.Style.FILL
    }

    // Thin 1dp border (white alpha 0.15)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#26FFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2A2A2D")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF5A36")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F1F1F1")
        typeface = Typeface.create(spaceGroteskTypeface, Typeface.BOLD)
        textAlign = Paint.Align.LEFT
    }

    private val pillRect = RectF()
    private val ringRect = RectF()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!areAnimationsDisabled()) {
            playAppearAnimation()
        }
    }

    fun update(newModel: PillDisplayModel, triggerSpring: Boolean) {
        val textChanged = newModel.text != lastText
        val oldRatio = model.progressRatio
        model = newModel
        alpha = newModel.opacity.coerceIn(0.35f, 1.0f)

        progressPaint.color = when {
            newModel.isChatMode -> Color.parseColor("#38BDF8")
            newModel.zone == ThresholdColorZone.RED -> Color.parseColor("#D92D20")
            newModel.zone == ThresholdColorZone.AMBER -> Color.parseColor("#E8A317")
            newModel.accentColor != 0 -> newModel.accentColor
            else -> Color.parseColor("#FF5A36")
        }

        if (areAnimationsDisabled()) {
            animatedSweepRatio = newModel.progressRatio
            bounceScale = 1.0f
        } else {
            if (oldRatio != newModel.progressRatio) {
                animateProgressSweep(oldRatio, newModel.progressRatio)
            }
            if (triggerSpring && textChanged) {
                playSpringBounce()
            }
        }

        lastText = newModel.text
        requestLayout()
        invalidate()
    }

    private fun areAnimationsDisabled(): Boolean {
        if (isLowRamDevice) return true
        val durationScale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
        }.getOrDefault(1.0f)
        return durationScale == 0f
    }

    private fun playAppearAnimation() {
        appearAnimator?.cancel()
        translationY = -dp(12f)
        alpha = 0f
        scaleX = 0.85f
        scaleY = 0.85f

        val transAnim = ValueAnimator.ofFloat(-dp(12f), 0f).apply {
            addUpdateListener { translationY = it.animatedValue as Float }
        }
        val alphaAnim = ValueAnimator.ofFloat(0f, model.opacity.coerceIn(0.35f, 1.0f)).apply {
            addUpdateListener { alpha = it.animatedValue as Float }
        }
        val scaleAnim = ValueAnimator.ofFloat(0.85f, 1.0f).apply {
            addUpdateListener {
                val s = it.animatedValue as Float
                scaleX = s
                scaleY = s
            }
        }

        appearAnimator = AnimatorSet().apply {
            duration = 280L
            interpolator = OvershootInterpolator(1.2f)
            playTogether(transAnim, alphaAnim, scaleAnim)
            start()
        }
    }

    private fun animateProgressSweep(fromRatio: Float, toRatio: Float) {
        sweepAnimator?.cancel()
        sweepAnimator = ValueAnimator.ofFloat(fromRatio, toRatio).apply {
            duration = 300L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                animatedSweepRatio = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun playSpringBounce() {
        bounceAnimator?.cancel()
        bounceAnimator = ValueAnimator.ofFloat(1.0f, 1.08f, 1.0f).apply {
            duration = 260L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                bounceScale = anim.animatedValue as Float
                scaleX = bounceScale
                scaleY = bounceScale
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        appearAnimator?.cancel()
        sweepAnimator?.cancel()
        bounceAnimator?.cancel()
        widthAnimator?.cancel()
        appearAnimator = null
        sweepAnimator = null
        bounceAnimator = null
        widthAnimator = null
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val scale = model.sizeScale.coerceIn(0.75f, 1.4f)
        val pillHeight = dp(24f * scale)
        textPaint.textSize = sp(11f * scale)
        val ringSize = dp(11f * scale)
        val hPadding = dp(10f * scale)
        val gap = dp(6f * scale)
        val textWidth = textPaint.measureText(model.text)
        val targetWidth = (hPadding * 2 + ringSize + gap + textWidth + dp(2f)).roundToInt()
        val maxWidthPx = dp(140f * scale).roundToInt()
        val desiredWidth = targetWidth.coerceIn(dp(64f * scale).roundToInt(), maxWidthPx)
        val desiredHeight = (pillHeight + dp(4f)).roundToInt()

        if (animatedWidth == 0 || areAnimationsDisabled()) {
            animatedWidth = desiredWidth
        } else if (animatedWidth != desiredWidth && (widthAnimator?.isRunning != true)) {
            val startW = animatedWidth
            widthAnimator?.cancel()
            widthAnimator = ValueAnimator.ofInt(startW, desiredWidth).apply {
                duration = 200L
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    animatedWidth = anim.animatedValue as Int
                    requestLayout()
                }
                start()
            }
        }

        setMeasuredDimension(animatedWidth, desiredHeight)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val scale = model.sizeScale.coerceIn(0.75f, 1.4f)
        val pad = dp(2f)
        pillRect.set(pad, pad, width - pad, height - pad)
        val cornerRadius = pillRect.height() / 2f

        // 1. Solid black capsule background
        canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, bgPaint)

        // 2. Thin 1dp border (white alpha 0.15)
        canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, borderPaint)

        // 3. Progress Ring
        val hPadding = dp(10f * scale)
        val ringDiameter = dp(11f * scale)
        val strokeW = dp(2.0f * scale)
        trackPaint.strokeWidth = strokeW
        progressPaint.strokeWidth = strokeW

        val ringLeft = pillRect.left + hPadding
        val ringTop = pillRect.centerY() - ringDiameter / 2f
        ringRect.set(ringLeft, ringTop, ringLeft + ringDiameter, ringTop + ringDiameter)

        canvas.drawOval(ringRect, trackPaint)
        val sweepRatio = if (areAnimationsDisabled()) model.progressRatio else animatedSweepRatio
        val sweep = (sweepRatio.coerceIn(0f, 1f)) * 360f
        if (sweep > 0f) {
            canvas.drawArc(ringRect, -90f, sweep, false, progressPaint)
        }

        // 4. Counter Text
        val textX = ringRect.right + dp(6f * scale)
        val fontMetrics = textPaint.fontMetrics
        val textBaseline = pillRect.centerY() - (fontMetrics.ascent + fontMetrics.descent) / 2f
        canvas.drawText(model.text, textX, textBaseline, textPaint)
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
    private fun sp(value: Float): Float = value * resources.displayMetrics.scaledDensity
}
