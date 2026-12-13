package ua.fiolet

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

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
            this.text = text
            textSize = size
            setTextColor(Color.WHITE)
            setPadding(0, 48, 0, 12)
        })
        fun button(text: String, action: () -> Unit) = list.addView(Button(this).apply {
            this.text = text
            setOnClickListener { action() }
        })
        fun toggle(t: Toggle) = list.addView(Switch(this).apply {
            text = t.title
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
                text = "${r.title}: ${prefs.num(r)}"
            }
            list.addView(label)
            list.addView(SeekBar(this).apply {
                max = r.max - r.min
                progress = prefs.num(r) - r.min
                setPadding(32, 16, 32, 32)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                        label.text = "${r.title}: ${r.min + p}"
                    }
                    override fun onStartTrackingTouch(s: SeekBar) {}
                    override fun onStopTrackingTouch(s: SeekBar) {
                        prefs.edit().putInt(r.key, r.min + s.progress).apply()
                    }
                })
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
        listOf(S.balls, S.ballSize, S.ballSpeed, S.bounce).forEach { range(it) }

        title("Панель громкости")
        toggle(S.volume)
        toggle(S.volumeLeft)
        listOf(S.volumeWidth, S.volumeHeight, S.volumeTop, S.volumeSeconds, S.volumeBalls).forEach { range(it) }

        title("Виджеты")
        button("Нарисовать свой виджет") { startActivity(Intent(this, DrawActivity::class.java)) }
        for ((type, name) in Widgets.all) {
            button("Добавить: $name") {
                getSystemService(AppWidgetManager::class.java)
                    .requestPinAppWidget(ComponentName(this, type), null, null)
            }
        }

        setContentView(ScrollView(this).apply {
            setBackgroundColor(PINK)
            fitsSystemWindows = true
            addView(list)
        })
    }
}
