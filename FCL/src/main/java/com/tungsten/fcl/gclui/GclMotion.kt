package com.tungsten.fcl.gclui

import android.animation.ValueAnimator
import android.content.Context
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator

/**
 * Apple 范式动效的轻量实现（仅用平台动画 API，无第三方依赖）：
 * - 可中断按压：按下一瞬缩小，松手以轻微回弹恢复，不打断点击事件；
 * - 入场弹簧：位移 + 透明度 + 缩放，减速曲线接近 iOS spring(damping: 0.86)；
 * - 触觉反馈：CONTEXT_CLICK 轻触；
 * - 全程尊重系统「移除动画 / 动画时长 0」设置。
 */
object GclMotion {
    fun reduceMotion(ctx: Context): Boolean = runCatching {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) <= 0f
    }.getOrDefault(false)

    fun springIn(view: View, delay: Long = 0L, offsetDp: Float = 22f, fromScale: Float = 0.965f) {
        if (reduceMotion(view.context)) {
            view.alpha = 1f
            view.translationY = 0f
            view.scaleX = 1f
            view.scaleY = 1f
            return
        }
        val d = view.resources.displayMetrics.density
        view.alpha = 0f
        view.translationY = offsetDp * d
        view.scaleX = fromScale
        view.scaleY = fromScale
        view.animate().cancel()
        view.animate()
            .alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
            .setStartDelay(delay)
            .setDuration(460)
            .setInterpolator(PathInterpolator(0.2f, 0.86f, 0.26f, 1f))
            .start()
    }

    /** 给可点击视图挂上「按下缩小 / 松手回弹」的触摸反馈，返回 false 不抢点击事件 */
    fun press(view: View) {
        if (reduceMotion(view.context)) return
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    v.animate().cancel()
                    v.animate().scaleX(0.965f).scaleY(0.965f)
                        .setDuration(150)
                        .setInterpolator(PathInterpolator(0.2f, 0.8f, 0.2f, 1f))
                        .start()
                }
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL -> {
                    v.animate().cancel()
                    v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(380)
                        .setInterpolator(OvershootInterpolator(1.6f))
                        .start()
                }
            }
            false
        }
    }

    /** 点击 + 轻触觉反馈 */
    fun tap(view: View, block: (View) -> Unit) {
        view.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            block(it)
        }
    }

    /** 数字滚动：从 0 滚到目标值，可带小数位与后缀 */
    fun countUp(view: android.widget.TextView, target: Float, decimals: Int = 0, suffix: String = "", duration: Long = 900L) {
        val ctx = view.context
        if (reduceMotion(ctx)) {
            view.text = formatNumber(target, decimals) + suffix
            return
        }
        val anim = ValueAnimator.ofFloat(0f, target).apply {
            this.duration = duration
            interpolator = DecelerateInterpolator(2.2f)
            addUpdateListener { a ->
                val value = a.animatedValue as Float
                view.text = formatNumber(value, decimals) + suffix
            }
        }
        anim.start()
    }

    private fun formatNumber(value: Float, decimals: Int): String =
        if (decimals <= 0) Math.round(value).toString()
        else String.format(java.util.Locale.US, "%.${decimals}f", value)

    fun decelerate(): PathInterpolator = PathInterpolator(0.22f, 0.82f, 0.28f, 1f)
}