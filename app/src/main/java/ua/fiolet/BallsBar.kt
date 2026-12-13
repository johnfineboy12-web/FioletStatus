package ua.fiolet

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Choreographer
import android.view.Surface
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.random.Random

private const val FRICTION = 1.5f
private const val GAP_DP = 1f      // запас хитбокса вокруг букв и значков

// Шторка с мячиками: они рисуются под буквами и отскакивают от них
class BallsBar(context: Context) : LinearLayout(context), SensorEventListener,
    Choreographer.FrameCallback {

    private class Ball(var x: Float, var y: Float, var vx: Float = 0f, var vy: Float = 0f)

    private val density = resources.displayMetrics.density
    private val count = context.prefs.num(S.balls)
    private val radius = context.prefs.num(S.ballSize) * density
    private val accel = context.prefs.num(S.ballSpeed).toFloat()
    private val floating = context.prefs.on(S.floatBar)
    private val bounce = if (floating) 1f else context.prefs.num(S.bounce) / 100f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val balls = mutableListOf<Ball>()
    private val sensors = context.getSystemService(SensorManager::class.java)
    private var ax = 0f
    private var ay = 0f
    private var last = 0L
    private var running = false

    init {
        setWillNotDraw(false)
    }

    private val kick: (Float) -> Unit = { strength ->
        for (ball in balls) Kick.push(strength, density).let { ball.vx += it.first; ball.vy += it.second }
    }

    fun start() {
        if (running) return
        val sensor = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: return
        running = true
        last = 0L
        sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        Kick.add(kick)
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun stop() {
        if (!running) return
        running = false
        sensors.unregisterListener(this)
        Kick.remove(kick)
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val gx = event.values[0]
        val gy = event.values[1]
        // учитываем поворот экрана
        val (x, y) = when (display?.rotation) {
            Surface.ROTATION_90 -> -gy to gx
            Surface.ROTATION_180 -> -gx to -gy
            Surface.ROTATION_270 -> gy to -gx
            else -> gx to gy
        }
        ax = -x
        ay = y
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    // Хитбоксы: буквы, значки и вырез камеры
    private fun obstacles(): List<RectF> {
        val list = mutableListOf<RectF>()
        fun add(view: android.view.View, dx: Int, dy: Int) {
            if (view.width == 0 || view.visibility != android.view.View.VISIBLE) return
            val left = (dx + view.left).toFloat()
            val top = (dy + view.top).toFloat()
            if (view is TextView) {
                val text = view.text.toString()
                val b = Rect()
                view.paint.getTextBounds(text, 0, text.length, b)
                val base = top + view.baseline
                list += RectF(left + b.left, base + b.top, left + b.right, base + b.bottom)
            } else if (view is ImageView || view is SignalView) {
                list += RectF(left, top, left + view.width, top + view.height)
            } else if (view is LinearLayout) {
                for (i in 0 until view.childCount) add(view.getChildAt(i), dx + view.left, dy + view.top)
            }
        }
        for (i in 0 until childCount) add(getChildAt(i), 0, 0)
        val location = IntArray(2)
        getLocationOnScreen(location)
        rootWindowInsets?.displayCutout?.boundingRects?.forEach {
            val r = RectF(it)
            r.offset(-location[0].toFloat(), -location[1].toFloat())
            if (r.bottom > 0 && r.top < height) list += r
        }
        return list
    }

    override fun doFrame(time: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)
        val dt = if (last == 0L) 0f else ((time - last) / 1e9f).coerceAtMost(0.05f)
        last = time
        if (width == 0 || height == 0) return
        val gap = GAP_DP * density
        val walls = obstacles().onEach { it.inset(-gap, -gap) }
        if (balls.isEmpty() && count > 0) {
            // по очереди слева и справа от камеры
            for (i in 0 until count) {
                val side = if (i % 2 == 0) 0.4f else 0.65f
                // когда мячиков много, раскидываем их вокруг
                val spread = if (i < 2) 0f else Random.nextFloat() * 0.16f - 0.08f
                balls += Ball(width * (side + spread), height * (0.3f + 0.4f * Random.nextFloat()))
            }
            invalidate()
        }
        var moved = false
        val steps = 4
        val h = dt / steps
        val damping = if (floating) 1f else exp(-FRICTION * h)
        val pull = if (floating) 0.25f else 1f
        repeat(steps) {
            for (ball in balls) {
                val oldX = ball.x
                val oldY = ball.y
                ball.vx = (ball.vx + ax * pull * accel * density * h) * damping
                ball.vy = (ball.vy + ay * pull * accel * density * h) * damping
                if (floating) drift(ball.vx, ball.vy, density).let { ball.vx = it.first; ball.vy = it.second }
                ball.x += ball.vx * h
                ball.y += ball.vy * h
                for (wall in walls) collide(ball, wall)
                keepInside(ball)
                if (abs(ball.x - oldX) + abs(ball.y - oldY) > 0.05f) moved = true
            }
            collideBalls()
        }
        if (moved) invalidate()
    }

    private fun collide(ball: Ball, wall: RectF) {
        val px = ball.x.coerceIn(wall.left, wall.right)
        val py = ball.y.coerceIn(wall.top, wall.bottom)
        val dx = ball.x - px
        val dy = ball.y - py
        val distance = hypot(dx, dy)
        if (distance >= radius) return
        val nx: Float
        val ny: Float
        if (distance > 0.001f) {
            nx = dx / distance
            ny = dy / distance
            ball.x = px + nx * radius
            ball.y = py + ny * radius
        } else {
            // мячик оказался внутри (например, изменился текст): выталкиваем вбок
            val toLeft = ball.x - wall.left < wall.right - ball.x
            nx = if (toLeft) -1f else 1f
            ny = 0f
            ball.x = if (toLeft) wall.left - radius else wall.right + radius
        }
        val speed = ball.vx * nx + ball.vy * ny
        if (speed < 0) {
            ball.vx -= (1 + bounce) * speed * nx
            ball.vy -= (1 + bounce) * speed * ny
        }
    }

    private fun keepInside(ball: Ball) {
        if (ball.x < radius) { ball.x = radius; ball.vx = abs(ball.vx) * bounce }
        if (ball.x > width - radius) { ball.x = width - radius; ball.vx = -abs(ball.vx) * bounce }
        if (ball.y < radius) { ball.y = radius; ball.vy = abs(ball.vy) * bounce }
        if (ball.y > height - radius) { ball.y = height - radius; ball.vy = -abs(ball.vy) * bounce }
    }

    private fun collideBalls() {
        for (i in balls.indices) for (j in i + 1 until balls.size) {
            val a = balls[i]
            val b = balls[j]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val distance = hypot(dx, dy)
            if (distance >= 2 * radius) continue
            val nx = if (distance > 0.001f) dx / distance else 1f
            val ny = if (distance > 0.001f) dy / distance else 0f
            val push = (2 * radius - distance) / 2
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

    override fun onDraw(canvas: Canvas) {
        for (ball in balls) canvas.drawCircle(ball.x, ball.y, radius, paint)
    }
}
