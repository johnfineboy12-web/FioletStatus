package ua.fiolet

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

// Своя панель громкости: режим звонка, ползунок с мячиками, три полоски
class VolumePanel(private val service: AccessibilityService) {
    private val audio = service.getSystemService(AudioManager::class.java)
    private val windows = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var panel: View? = null
    private var slider: Slider? = null
    private var mode: Icon? = null
    private var stream = AudioManager.STREAM_MUSIC
    private val grabbed = mutableSetOf<Int>()
    private var repeat: Runnable? = null
    private val hider = Runnable { hide() }

    // в камере кнопки громкости должны оставаться кнопками съёмки
    private val cameras = mutableSetOf<String>()
    private val camera = service.getSystemService(CameraManager::class.java)
    private val watcher = object : CameraManager.AvailabilityCallback() {
        override fun onCameraAvailable(id: String) { cameras.remove(id) }
        override fun onCameraUnavailable(id: String) { cameras.add(id) }
    }

    init {
        camera.registerAvailabilityCallback(watcher, handler)
    }

    private fun dp(v: Int) = (v * service.resources.displayMetrics.density).toInt()

    fun destroy() {
        camera.unregisterAvailabilityCallback(watcher)
        repeat?.let { handler.removeCallbacks(it) }
        hide()
    }

    fun onKey(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (event.action == KeyEvent.ACTION_UP) {
            repeat?.let { handler.removeCallbacks(it) }
            return grabbed.remove(code)
        }
        if (event.repeatCount > 0) return code in grabbed
        // при звонке, блокировке, выключенном экране и в камере работает обычная система
        if (!service.prefs.on(S.volume) || cameras.isNotEmpty() ||
            audio.mode == AudioManager.MODE_RINGTONE ||
            !service.getSystemService(PowerManager::class.java).isInteractive ||
            service.getSystemService(KeyguardManager::class.java).isKeyguardLocked
        ) return false
        grabbed += code
        val direction = if (code == KeyEvent.KEYCODE_VOLUME_UP) {
            AudioManager.ADJUST_RAISE
        } else {
            AudioManager.ADJUST_LOWER
        }
        stream = if (audio.mode == AudioManager.MODE_IN_CALL ||
            audio.mode == AudioManager.MODE_IN_COMMUNICATION
        ) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
        repeat?.let { handler.removeCallbacks(it) }
        val step = object : Runnable {
            var first = true
            override fun run() {
                audio.adjustStreamVolume(stream, direction, 0)
                show()
                handler.postDelayed(this, if (first) 400L else 80L)
                first = false
            }
        }
        repeat = step
        step.run()
        return true
    }

    private fun later() {
        handler.removeCallbacks(hider)
        handler.postDelayed(hider, service.prefs.num(S.volumeSeconds) * 1000L)
    }

    fun hide() {
        handler.removeCallbacks(hider)
        panel?.let { windows.removeView(it) }
        panel = null
        slider = null
        mode = null
    }

    private fun show() {
        later()
        slider?.let { it.invalidate(); return }
        val width = dp(service.prefs.num(S.volumeWidth))
        val ringer = Icon(service) { canvas, w, h, p -> drawMode(canvas, w, h, p) }
        ringer.setOnClickListener { nextMode(); it.invalidate(); later() }
        val bars = Icon(service) { canvas, w, h, p ->
            for (i in -1..1) {
                val y = h / 2 + i * h * 0.18f
                canvas.drawRect(w * 0.28f, y - h * 0.035f, w * 0.72f, y + h * 0.035f, p)
            }
        }
        bars.setOnClickListener {
            hide()
            service.startActivity(
                Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        val track = Slider(service)
        val view = object : LinearLayout(service) {
            override fun onTouchEvent(e: MotionEvent): Boolean {
                if (e.action == MotionEvent.ACTION_OUTSIDE) hide()
                return true
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            addView(ringer, LinearLayout.LayoutParams(width, width))
            addView(track, LinearLayout.LayoutParams(width, dp(service.prefs.num(S.volumeHeight))).apply {
                topMargin = dp(6)
                bottomMargin = dp(6)
            })
            addView(bars, LinearLayout.LayoutParams(width, width))
        }
        val params = WindowManager.LayoutParams(
            -2, -2,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or
                if (service.prefs.on(S.volumeLeft)) Gravity.START else Gravity.END
            x = dp(8)
            y = dp(service.prefs.num(S.volumeTop))
        }
        windows.addView(view, params)
        panel = view
        slider = track
        mode = ringer
    }

    private fun nextMode() {
        if (!service.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted) {
            Toast.makeText(service, "ОТКРОЙ РОЗОВЫЙ И ДАЙ ДОСТУП «НЕ БЕСПОКОИТЬ»", Toast.LENGTH_LONG).show()
            return
        }
        audio.ringerMode = when (audio.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
    }

    // Пиксельные значки: колокольчик, вибрация, зачёркнутый колокольчик
    private fun drawMode(c: Canvas, w: Float, h: Float, p: Paint) {
        val u = w / 16
        fun block(x: Int, y: Int, bw: Int, bh: Int) =
            c.drawRect(x * u, y * u, (x + bw) * u, (y + bh) * u, p)
        if (audio.ringerMode == AudioManager.RINGER_MODE_VIBRATE) {
            block(6, 4, 4, 8)
            block(3, 5, 1, 6)
            block(12, 5, 1, 6)
            return
        }
        block(7, 3, 2, 1)
        block(6, 4, 4, 2)
        block(5, 6, 6, 4)
        block(4, 10, 8, 1)
        block(7, 12, 2, 1)
        if (audio.ringerMode == AudioManager.RINGER_MODE_SILENT) {
            for (i in 0 until 10) block(3 + i, 3 + i, 1, 1)
        }
    }

    private class Icon(context: Context, val paintIcon: (Canvas, Float, Float, Paint) -> Unit) : View(context) {
        private val paint = Paint().apply { color = Color.WHITE }
        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(PINK)
            paintIcon(canvas, width.toFloat(), height.toFloat(), paint)
        }
    }

    private class Ball(var x: Float, var y: Float, var vx: Float, var vy: Float)

    private inner class Slider(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val balls = mutableListOf<Ball>()
        private var last = 0L
        private val radius = dp(context.prefs.num(S.ballSize)).toFloat()

        private val kick: (Float) -> Unit = { strength ->
            val unit = resources.displayMetrics.density
            for (b in balls) Kick.push(strength, unit).let { b.vx += it.first; b.vy += it.second }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            Kick.add(kick)
        }

        override fun onDetachedFromWindow() {
            Kick.remove(kick)
            super.onDetachedFromWindow()
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            val pad = dp(6).toFloat()
            val part = 1 - ((e.y - pad) / (height - 2 * pad)).coerceIn(0f, 1f)
            val min = audio.getStreamMinVolume(stream)
            val max = audio.getStreamMaxVolume(stream)
            audio.setStreamVolume(stream, (min + part * (max - min)).roundToInt(), 0)
            invalidate()
            later()
            return true
        }

        override fun onDraw(c: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            c.drawColor(PINK)
            val pad = dp(6).toFloat()
            paint.color = Color.WHITE
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(2).toFloat()
            c.drawRect(pad / 2, pad / 2, w - pad / 2, h - pad / 2, paint)
            paint.style = Paint.Style.FILL
            val max = audio.getStreamMaxVolume(stream).coerceAtLeast(1)
            val level = audio.getStreamVolume(stream).toFloat() / max
            val top = h - pad - (h - 2 * pad) * level
            c.drawRect(pad, top, w - pad, h - pad, paint)
            // значок: нота или трубка, цвет зависит от заливки
            val u = w / 16
            paint.color = if (h - pad - top > u * 10) PINK else Color.WHITE
            val base = h - pad - u
            fun block(x: Int, y: Int, bw: Int, bh: Int) =
                c.drawRect(x * u, base - y * u, (x + bw) * u, base - (y - bh) * u, paint)
            if (stream == AudioManager.STREAM_VOICE_CALL) {
                block(5, 8, 2, 6); block(5, 2, 6, 2); block(9, 8, 2, 2); block(9, 4, 2, 2)
            } else {
                block(5, 4, 3, 2); block(7, 8, 1, 5); block(7, 8, 4, 2); block(10, 7, 1, 4); block(8, 3, 3, 2)
            }
            moveBalls(c, w, h)
            postInvalidateOnAnimation()
        }

        private fun moveBalls(c: Canvas, w: Float, h: Float) {
            val count = context.prefs.num(S.volumeBalls)
            while (balls.size < count) {
                balls += Ball(
                    w * (0.25f + Random.nextFloat() / 2), h * Random.nextFloat() * 0.6f,
                    dp(Random.nextInt(-60, 60)).toFloat(), 0f
                )
            }
            val now = System.nanoTime()
            val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.03f)
            last = now
            val floating = context.prefs.on(S.floatVolume)
            val bounce = if (floating) 1f else context.prefs.num(S.bounce) / 100f
            val unit = context.resources.displayMetrics.density
            for (b in balls) {
                if (floating) {
                    drift(b.vx, b.vy, unit).let { b.vx = it.first; b.vy = it.second }
                } else {
                    b.vy += dp(500) * dt
                }
                b.x += b.vx * dt
                b.y += b.vy * dt
                if (b.x < radius) { b.x = radius; b.vx = abs(b.vx) }
                if (b.x > w - radius) { b.x = w - radius; b.vx = -abs(b.vx) }
                if (b.y < radius) { b.y = radius; b.vy = abs(b.vy) }
                if (b.y > h - radius) {
                    b.y = h - radius
                    b.vy = -abs(b.vy) * bounce
                    // чтобы мячики не засыпали, пока панель открыта
                    if (!floating && abs(b.vy) < dp(80)) b.vy = -dp(Random.nextInt(150, 300)).toFloat()
                }
                // белый с розовой обводкой виден и на розовом, и на белом
                paint.color = Color.WHITE
                c.drawCircle(b.x, b.y, radius, paint)
                paint.color = PINK
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(1).toFloat()
                c.drawCircle(b.x, b.y, radius, paint)
                paint.style = Paint.Style.FILL
            }
        }
    }
}
