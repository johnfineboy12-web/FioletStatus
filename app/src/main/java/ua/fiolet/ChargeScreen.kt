package ua.fiolet

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.WindowManager

// Анимация при подключении кабеля: череп, полоска здоровья и ХП
class ChargeScreen(private val service: AccessibilityService) {
    private val windows = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var view: View? = null
    private val hider = Runnable { hide() }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_POWER_CONNECTED) show() else hide()
        }
    }

    init {
        service.registerReceiver(receiver, IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        })
    }

    fun destroy() {
        service.unregisterReceiver(receiver)
        hide()
    }

    private fun hide() {
        handler.removeCallbacks(hider)
        view?.let { windows.removeView(it) }
        view = null
    }

    private fun show() {
        if (!service.prefs.on(S.charge)) return
        hide()
        val screen = Screen(service)
        screen.setOnClickListener { hide() }
        val params = WindowManager.LayoutParams(
            -1, -1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        windows.addView(screen, params)
        view = screen
        handler.postDelayed(hider, service.prefs.num(S.chargeSeconds) * 1000L)
    }

    private class Screen(context: Context) : View(context) {
        private val start = SystemClock.uptimeMillis()
        private val percent = context.getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        private val word = if (context.prefs.on(S.russian)) "ХП" else "HP"
        private val skull = context.getDrawable(R.drawable.skull)!!
        private val paint = Paint().apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        override fun onDraw(c: Canvas) {
            val t = SystemClock.uptimeMillis() - start
            val w = width.toFloat()
            val h = height.toFloat()
            c.drawColor(PINK)
            // череп подпрыгивает и иногда дёргается, как при глитче
            val size = (w * 1.3f * (1f + 0.05f * kotlin.math.sin(t / 120f))).toInt()
            val shift = if (t % 700 < 90) (w * 0.04f).toInt() else 0
            val left = (width - size) / 2 + shift
            val top = (h * 0.36f).toInt() - size / 2
            skull.setBounds(left, top, left + size, top + size)
            skull.draw(c)
            // полоска заполняется до текущего заряда
            val shown = (percent * (t / 900f).coerceAtMost(1f)).toInt()
            paint.textSize = w * 0.16f
            c.drawText("$shown $word", w / 2, h * 0.68f, paint)
            val cell = w * 0.07f
            val x0 = w / 2 - cell * 5
            for (i in 0 until 10) {
                paint.style = if (i < (shown + 9) / 10) Paint.Style.FILL else Paint.Style.STROKE
                paint.strokeWidth = 5f
                c.drawRect(x0 + i * cell + 6, h * 0.72f, x0 + (i + 1) * cell - 6, h * 0.72f + cell * 1.4f, paint)
            }
            paint.style = Paint.Style.FILL
            // помехи
            if (t % 700 < 90) {
                c.drawRect(0f, h * 0.3f, w * 0.6f, h * 0.3f + 14, paint)
                c.drawRect(w * 0.4f, h * 0.47f, w, h * 0.47f + 8, paint)
            }
            postInvalidateOnAnimation()
        }
    }
}
