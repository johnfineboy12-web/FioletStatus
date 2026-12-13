package ua.fiolet

import android.app.Activity
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

// темнее строки, чтобы она не сливалась с приложением
private val APP_COLOR = 0xFF8E1656.toInt()

class MainActivity : Activity() {
    override fun onResume() {
        super.onResume()
        Widgets.refresh(this, true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 96)
        }
        fun title(text: String, size: Float = 22f) = list.addView(TextView(this).apply {
            this.text = text.uppercase()
            textSize = size
            setTextColor(Color.WHITE)
            setPadding(0, 48, 0, 12)
        })
        fun button(text: String, action: () -> Unit) = list.addView(Button(this).apply {
            this.text = text.uppercase()
            setOnClickListener { action() }
        })
        fun toggle(t: Toggle) = list.addView(Switch(this).apply {
            text = t.title.uppercase()
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(0, 16, 0, 16)
            isChecked = prefs.on(t)
            setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean(t.key, v).apply() }
        })
        fun range(r: Range) {
            val label = TextView(this).apply {
                textSize = 16f
                setTextColor(Color.WHITE)
                text = "${r.title}: ${prefs.num(r)}".uppercase()
            }
            list.addView(label)
            list.addView(SeekBar(this).apply {
                max = r.max - r.min
                progress = prefs.num(r) - r.min
                setPadding(32, 16, 32, 32)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                        label.text = "${r.title}: ${r.min + p}".uppercase()
                    }
                    override fun onStartTrackingTouch(s: SeekBar) {}
                    override fun onStopTrackingTouch(s: SeekBar) {
                        prefs.edit().putInt(r.key, r.min + s.progress).apply()
                    }
                })
            })
        }
        // любое число мячиков вписывается руками
        fun number(r: Range) {
            list.addView(TextView(this).apply {
                text = "${r.title} (до ${r.max})".uppercase()
                textSize = 16f
                setTextColor(Color.WHITE)
            })
            list.addView(EditText(this).apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                setTextColor(Color.WHITE)
                setText(prefs.num(r).toString())
                doAfter { value ->
                    prefs.edit().putInt(r.key, value.coerceIn(r.min, r.max)).apply()
                }
            })
        }
        fun open(action: String) = startActivity(Intent(action))

        title("Доступы")
        button("1. Спец. возможности") { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
        button("2. Значки уведомлений") { open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
        button("3. Статистика (время в телефоне)") { open(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
        button("4. «Не беспокоить» (кнопка режима)") {
            open(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        }

        title("Верхняя строка")
        listOf(S.bar, S.clock, S.date, S.notes, S.network, S.signal, S.percent, S.russian).forEach { toggle(it) }
        range(S.barHeight)

        title("Мячики")
        number(S.balls)
        toggle(S.floatBar)
        listOf(S.ballSize, S.ballSpeed, S.bounce).forEach { range(it) }

        listOf(S.kickNotes, S.kickKeys, S.kickShake).forEach { toggle(it) }

        title("Панель громкости")
        toggle(S.volume)
        toggle(S.volumeLeft)
        listOf(S.volumeWidth, S.volumeHeight, S.volumeTop, S.volumeSeconds).forEach { range(it) }
        number(S.volumeBalls)
        toggle(S.floatVolume)

        title("Зарядка")
        toggle(S.charge)
        range(S.chargeSeconds)

        title("Живые обои")
        number(S.wallBalls)
        toggle(S.floatWall)
        range(S.wallSize)
        number(S.wallSkulls)
        range(S.skullSize)
        toggle(S.wallPicture)
        button("Рисовать на обоях") {
            startActivity(Intent(this, DrawActivity::class.java).putExtra("wall", true))
        }
        button("Поставить живые обои") {
            startActivity(
                Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
                    WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    ComponentName(this, BallsWallpaper::class.java)
                )
            )
        }

        title("Виджеты")
        button("Нарисовать свой виджет") { startActivity(Intent(this, DrawActivity::class.java)) }
        for ((type, name) in Widgets.all) {
            button("Добавить: $name") {
                getSystemService(AppWidgetManager::class.java)
                    .requestPinAppWidget(ComponentName(this, type), null, null)
            }
        }

        setContentView(ScrollView(this).apply {
            setBackgroundColor(APP_COLOR)
            fitsSystemWindows = true
            addView(list)
        })
    }
}

private fun EditText.doAfter(action: (Int) -> Unit) = addTextChangedListener(object : TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    override fun afterTextChanged(s: Editable?) {
        s?.toString()?.toIntOrNull()?.let(action)
    }
})
