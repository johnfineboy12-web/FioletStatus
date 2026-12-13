package ua.fiolet

import android.content.Context
import android.content.SharedPreferences

// Все настройки приложения
val Context.prefs: SharedPreferences
    get() = getSharedPreferences("settings", Context.MODE_PRIVATE)

val PINK: Int = 0xFFFF4FA3.toInt()

class Toggle(val key: String, val title: String, val def: Boolean = true)
class Range(val key: String, val title: String, val min: Int, val max: Int, val def: Int)

fun SharedPreferences.on(t: Toggle) = getBoolean(t.key, t.def)
fun SharedPreferences.num(r: Range) = getInt(r.key, r.def)

object S {
    val kickNotes = Toggle("kickNotes", "Разлёт при уведомлении")
    val kickKeys = Toggle("kickKeys", "Толчки при наборе текста")
    val kickShake = Toggle("kickShake", "Толчки от вибрации и встряски")
    val wallSkulls = Range("wallSkulls", "Черепков на обоях", 0, 100, 3)
    val skullSize = Range("skullSize", "Размер черепков", 12, 80, 32)
    val floatBar = Toggle("floatBar", "Невесомость в строке")
    val floatVolume = Toggle("floatVolume", "Невесомость в панели")
    val floatWall = Toggle("floatWall", "Невесомость на обоях")
    val charge = Toggle("charge", "Анимация зарядки")
    val chargeSeconds = Range("chargeSeconds", "Длится, сек", 1, 10, 3)
    val wallBalls = Range("wallBalls", "Мячиков на обоях", 0, 300, 15)
    val wallSize = Range("wallSize", "Размер мячиков на обоях", 4, 40, 14)
    val wallPicture = Toggle("wallPicture", "Мой рисунок на обоях")
    val bar = Toggle("bar", "Розовая строка")
    val clock = Toggle("clock", "Часы")
    val date = Toggle("date", "Дата рядом с часами", false)
    val notes = Toggle("notes", "Значки уведомлений")
    val network = Toggle("network", "Название сети")
    val signal = Toggle("signal", "Полоски связи")
    val percent = Toggle("percent", "Проценты батареи")
    val russian = Toggle("russian", "Подписи по-русски")
    val barHeight = Range("barHeight", "Высота строки", 20, 48, 24)

    val balls = Range("balls", "Мячиков в строке", 0, 300, 2)
    val ballSize = Range("ballSize", "Размер", 2, 9, 5)
    val ballSpeed = Range("ballSpeed", "Скорость", 10, 150, 70)
    val bounce = Range("bounce", "Отскок, %", 0, 95, 80)

    val volume = Toggle("volume", "Своя панель громкости")
    val volumeLeft = Toggle("volumeLeft", "Панель слева", false)
    val volumeWidth = Range("volumeWidth", "Ширина", 32, 90, 44)
    val volumeHeight = Range("volumeHeight", "Высота ползунка", 120, 300, 180)
    val volumeTop = Range("volumeTop", "Отступ сверху", 40, 500, 180)
    val volumeSeconds = Range("volumeSeconds", "Прятать через, сек", 1, 8, 3)
    val volumeBalls = Range("volumeBalls", "Мячиков в панели", 0, 300, 2)
}
