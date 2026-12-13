package ua.fiolet

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout

class MainActivity : Activity() {
    override fun onResume() {
        super.onResume()
        ScreenTimeWidget.refresh(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fun button(title: String, action: String) = Button(this).apply {
            text = title
            setOnClickListener { startActivity(Intent(action)) }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 300, 48, 48)
            addView(button("1. Спец. возможности", Settings.ACTION_ACCESSIBILITY_SETTINGS))
            addView(button("2. Значки уведомлений", Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            addView(button("3. Доступ к статистике (для виджета)", Settings.ACTION_USAGE_ACCESS_SETTINGS))
            addView(Button(this@MainActivity).apply {
                text = "4. Добавить виджет"
                setOnClickListener {
                    getSystemService(AppWidgetManager::class.java).requestPinAppWidget(
                        ComponentName(this@MainActivity, ScreenTimeWidget::class.java), null, null
                    )
                }
            })
        })
    }
}
