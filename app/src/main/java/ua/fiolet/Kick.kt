package ua.fiolet

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Толчок для всех мячиков: уведомление, набор текста, вибрация
object Kick {
    private val listeners = mutableSetOf<(Float) -> Unit>()

    fun add(listener: (Float) -> Unit) { listeners += listener }
    fun remove(listener: (Float) -> Unit) { listeners -= listener }

    // strength: 1 сильный толчок, 0.2 лёгкий
    fun send(strength: Float) = listeners.toList().forEach { it(strength) }

    // случайная добавка к скорости; unit это плотность экрана
    fun push(strength: Float, unit: Float): Pair<Float, Float> {
        val angle = Random.nextFloat() * 2 * PI.toFloat()
        val speed = strength * unit * (180 + Random.nextInt(140))
        return cos(angle) * speed to sin(angle) * speed
    }
}
