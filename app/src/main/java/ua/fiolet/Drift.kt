package ua.fiolet

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// Невесомость: мячик не останавливается, но и не разгоняется слишком сильно.
// unit это плотность экрана (пикселей в одном dp)
fun drift(vx: Float, vy: Float, unit: Float): Pair<Float, Float> {
    val min = 30 * unit
    val max = 140 * unit
    var x = vx
    var y = vy
    val speed = hypot(x, y)
    if (speed < unit) {
        val angle = Random.nextFloat() * 2 * PI.toFloat()
        x = cos(angle) * min
        y = sin(angle) * min
    } else if (speed < min) {
        x *= min / speed
        y *= min / speed
    } else if (speed > max) {
        // после толчка пальцем плавно замедляется
        x *= 0.99f
        y *= 0.99f
    }
    // чтобы не прыгал бесконечно строго вверх-вниз
    if (abs(x) < min / 3) x = if (x < 0) -min / 3 else min / 3
    return x to y
}
