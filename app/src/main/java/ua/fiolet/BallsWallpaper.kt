package ua.fiolet

import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.random.Random

// Живые обои: мячики катаются по наклону и разлетаются от пальца
class BallsWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = BallsEngine()

    // и мячики, и черепки; у черепков свой размер
    private class Ball(
        var x: Float, var y: Float, var vx: Float = 0f, var vy: Float = 0f,
        var radius: Float = 0f, val skull: Boolean = false
    )

    private inner class BallsEngine : Engine(), SensorEventListener {
        private val handler = Handler(Looper.getMainLooper())
        private val sensors = getSystemService(SensorManager::class.java)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val density = resources.displayMetrics.density
        private val balls = mutableListOf<Ball>()
        private var picture: android.graphics.Bitmap? = null
        private var frame = RectF()
        private var w = 0f
        private var h = 0f
        private var ax = 0f
        private var ay = 0f
        private val skullImage = getDrawable(R.drawable.skull)!!
        private var visible = false
        private val step = object : Runnable {
            override fun run() {
                if (!visible) return
                move(0.016f)
                draw()
                handler.postDelayed(this, 16)
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
        }

        // настройки и рисунок перечитываются при каждом возвращении на главный экран
        private fun load() {
            fill(false, prefs.num(S.wallBalls), prefs.num(S.wallSize) * density)
            fill(true, prefs.num(S.wallSkulls), prefs.num(S.skullSize) * density)
            val file = Widgets.drawing(this@BallsWallpaper)
            picture = if (prefs.on(S.wallPicture) && file.exists()) {
                BitmapFactory.decodeFile(file.path)
            } else null
            val half = w * 0.35f
            frame = if (picture != null) {
                RectF(w / 2 - half, h * 0.42f - half / 2, w / 2 + half, h * 0.42f + half / 2)
            } else RectF()
        }

        private fun fill(skull: Boolean, count: Int, radius: Float) {
            val same = balls.filter { it.skull == skull }
            same.drop(count).forEach { balls.remove(it) }
            repeat(count - same.size) {
                balls += Ball(Random.nextFloat() * w, Random.nextFloat() * h, skull = skull)
            }
            balls.filter { it.skull == skull }.forEach { it.radius = radius }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            w = width.toFloat()
            h = height.toFloat()
            load()
            draw()
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            handler.removeCallbacks(step)
            sensors.unregisterListener(this)
            visible = isVisible
            if (!isVisible) return
            if (w > 0) load()
            sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let {
                sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
            handler.post(step)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            onVisibilityChanged(false)
        }

        override fun onDestroy() {
            onVisibilityChanged(false)
            super.onDestroy()
        }

        override fun onSensorChanged(event: SensorEvent) {
            ax = -event.values[0]
            ay = event.values[1]
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

        override fun onTouchEvent(event: MotionEvent) {
            if (event.action != MotionEvent.ACTION_DOWN && event.action != MotionEvent.ACTION_MOVE) return
            val reach = 90 * density
            for (b in balls) {
                val dx = b.x - event.x
                val dy = b.y - event.y
                val d = hypot(dx, dy)
                if (d >= reach || d < 1f) continue
                val push = (1 - d / reach) * 900 * density
                b.vx += dx / d * push
                b.vy += dy / d * push
            }
        }

        private fun move(dt: Float) {
            val accel = prefs.num(S.ballSpeed) * density
            val floating = prefs.on(S.floatWall)
            val bounce = if (floating) 1f else prefs.num(S.bounce) / 100f
            val damping = if (floating) 1f else exp(-0.8f * dt)
            val pull = if (floating) 0.25f else 1f
            for (b in balls) {
                val radius = b.radius
                b.vx = (b.vx + ax * pull * accel * dt) * damping
                b.vy = (b.vy + ay * pull * accel * dt) * damping
                if (floating) drift(b.vx, b.vy, density).let { b.vx = it.first; b.vy = it.second }
                b.x += b.vx * dt
                b.y += b.vy * dt
                if (b.x < radius) { b.x = radius; b.vx = abs(b.vx) * bounce }
                if (b.x > w - radius) { b.x = w - radius; b.vx = -abs(b.vx) * bounce }
                if (b.y < radius) { b.y = radius; b.vy = abs(b.vy) * bounce }
                if (b.y > h - radius) { b.y = h - radius; b.vy = -abs(b.vy) * bounce }
                // отскок от рамки с рисунком
                if (!frame.isEmpty && b.x > frame.left - radius && b.x < frame.right + radius &&
                    b.y > frame.top - radius && b.y < frame.bottom + radius
                ) {
                    val left = b.x - (frame.left - radius)
                    val right = frame.right + radius - b.x
                    val top = b.y - (frame.top - radius)
                    val bottom = frame.bottom + radius - b.y
                    when (minOf(left, right, top, bottom)) {
                        left -> { b.x = frame.left - radius; b.vx = -abs(b.vx) * bounce }
                        right -> { b.x = frame.right + radius; b.vx = abs(b.vx) * bounce }
                        top -> { b.y = frame.top - radius; b.vy = -abs(b.vy) * bounce }
                        else -> { b.y = frame.bottom + radius; b.vy = abs(b.vy) * bounce }
                    }
                }
            }
            for (i in balls.indices) for (j in i + 1 until balls.size) {
                val a = balls[i]
                val b = balls[j]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val reach = a.radius + b.radius
                if (abs(dx) >= reach || abs(dy) >= reach) continue
                val d = hypot(dx, dy)
                if (d >= reach) continue
                val nx = if (d > 0.001f) dx / d else 1f
                val ny = if (d > 0.001f) dy / d else 0f
                val push = (reach - d) / 2
                a.x -= nx * push; a.y -= ny * push
                b.x += nx * push; b.y += ny * push
                val speed = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny
                if (speed < 0) {
                    val k = (1 + bounce) * speed / 2
                    a.vx += k * nx; a.vy += k * ny
                    b.vx -= k * nx; b.vy -= k * ny
                }
            }
        }

        private fun draw() {
            val canvas: Canvas = surfaceHolder.lockHardwareCanvas() ?: return
            canvas.drawColor(PINK)
            picture?.let {
                canvas.drawBitmap(it, null, frame, null)
                paint.color = Color.WHITE
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3 * density
                canvas.drawRect(frame, paint)
                paint.style = Paint.Style.FILL
            }
            paint.color = Color.WHITE
            for (b in balls) {
                if (b.skull) {
                    // сам череп занимает примерно половину картинки значка
                    val half = (b.radius * 1.9f).toInt()
                    skullImage.setBounds(
                        b.x.toInt() - half, b.y.toInt() - half,
                        b.x.toInt() + half, b.y.toInt() + half
                    )
                    skullImage.draw(canvas)
                } else {
                    canvas.drawCircle(b.x, b.y, b.radius, paint)
                }
            }
            surfaceHolder.unlockCanvasAndPost(canvas)
        }
    }
}
