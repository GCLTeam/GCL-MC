package com.tungsten.fcl.gclui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.View
import java.lang.ref.WeakReference
import kotlin.math.abs

/**
 * GV1.0.2 倾斜立体动效（参考「Apple iPhone 倾斜桌面」）：
 * 全 App 的玻璃卡片跟随重力感应做小角度 3D 倾斜（rotationX / rotationY），带低通滤波防抖。
 * 系统关掉动画（reduce motion）时不注册监听，避免无谓耗电。
 */
object GclTilt {
    private class Item(val ref: WeakReference<View>, val maxDeg: Float)
    private val items = ArrayList<Item>()
    private var sensorManager: SensorManager? = null
    private var listener: SensorEventListener? = null
    private var filteredX = 0f
    private var filteredY = 0f

    fun attach(v: View, maxDeg: Float = 3f) {
        if (GclMotion.reduceMotion(v.context)) return
        v.cameraDistance = 12000f * v.resources.displayMetrics.density
        items.removeAll { it.ref.get() == null }
        items.add(Item(WeakReference(v), maxDeg))
        ensureSensor(v.context.applicationContext)
    }

    private fun ensureSensor(ctx: Context) {
        if (listener != null) return
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (e.values.size < 2) return
                // 重力向量：竖屏时 y≈9.8，x 左右倾斜，z/平面倾斜用 y-x 组合
                filteredX += (e.values[1] - filteredX) * 0.12f
                filteredY += (e.values[0] - filteredY) * 0.12f
                val ny = (-filteredY / 9.81f).coerceIn(-0.6f, 0.6f)   // 左右倾
                val nx = ((filteredX - 9.81f) / 9.81f).coerceIn(-0.6f, 0.6f) // 前后倾
                val it = items.iterator()
                while (it.hasNext()) {
                    val item = it.next()
                    val v = item.ref.get()
                    if (v == null) { it.remove(); continue }
                    if (!v.isAttachedToWindow) continue
                    v.rotationY = ny * item.maxDeg
                    v.rotationX = -nx * item.maxDeg
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sm.registerListener(l, acc, SensorManager.SENSOR_DELAY_UI)
        listener = l
        sensorManager = sm
    }

    @Suppress("unused")
    private fun magnitude(a: Float, b: Float) = abs(a) + abs(b)
}
