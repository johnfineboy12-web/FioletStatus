package ua.fiolet

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.content.SharedPreferences
import android.view.KeyEvent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.sqrt
import android.os.PowerManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.TextView
import android.widget.ImageView
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Отступ по бокам (dp)
private const val SIDE_DP = 20

class BarService : AccessibilityService() {
    private var bar: BallsBar? = null
    private var shownIcons: List<Icon>? = null
    private lateinit var clock: TextView
    private lateinit var icons: LinearLayout
    private lateinit var status: TextView
    private lateinit var signal: SignalView
    private lateinit var percent: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var volume: VolumePanel? = null
    private var charge: ChargeScreen? = null
    private val changed = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        removeBar()
        volume?.hide()
        addBar()
        update()
    }
    private val tick = object : Runnable {
        override fun run() {
            update()
            listenShake(prefs.on(S.kickShake) && getSystemService(PowerManager::class.java).isInteractive)
            if (getSystemService(PowerManager::class.java).isInteractive) {
                Widgets.refresh(this@BarService, false)
            }
            handler.postDelayed(this, 2000)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onServiceConnected() {
        volume = VolumePanel(this)
        charge = ChargeScreen(this)
        prefs.registerOnSharedPreferenceChangeListener(changed)
        addBar()
        handler.post(tick)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean = volume?.onKey(event) ?: false

    private fun removeBar() {
        bar?.let {
            it.stop()
            getSystemService(WindowManager::class.java).removeView(it)
        }
        bar = null
        shownIcons = null
    }

    private fun addBar() {
        if (!prefs.on(S.bar)) return
        fun text() = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 14f
        }
        clock = text()
        status = text()
        signal = SignalView(this)
        percent = text()
        icons = LinearLayout(this)
        val view = BallsBar(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(PINK)
            setPadding(dp(SIDE_DP), 0, dp(SIDE_DP), 0)
            addView(clock)
            addView(icons)
            addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
            addView(status)
            addView(signal, LinearLayout.LayoutParams(-2, -2).apply {
                marginStart = dp(6)
                marginEnd = dp(8)
            })
            addView(percent)
        }
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        val height = if (id > 0) resources.getDimensionPixelSize(id) else dp(40)
        val params = WindowManager.LayoutParams(
            -1, dp(prefs.num(S.barHeight)),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP
            y = maxOf(0, (height - dp(prefs.num(S.barHeight))) / 2)
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        getSystemService(WindowManager::class.java).addView(view, params)
        bar = view
    }

    private fun network(): String {
        val ru = prefs.on(S.russian)
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return if (ru) "НЕТ СЕТИ" else "OFFLINE"
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return if (ru) "ВАЙФАЙ" else "WI-FI"
        return when (getSystemService(TelephonyManager::class.java).dataNetworkType) {
            TelephonyManager.NETWORK_TYPE_NR -> if (ru) "5Г" else "5G"
            TelephonyManager.NETWORK_TYPE_LTE -> if (ru) "ЛТЕ" else "LTE"
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_UMTS -> if (ru) "3Г" else "3G"
            TelephonyManager.NETWORK_TYPE_EDGE -> if (ru) "Е" else "E"
            else -> if (ru) "СЕТЬ" else "NET"
        }
    }

    // Уровень сигнала от 0 до 4: Wi-Fi или мобильная сеть
    private fun signalLevel(): Int {
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            val dbm = caps.signalStrength
            return when {
                dbm >= -55 -> 4
                dbm >= -67 -> 3
                dbm >= -75 -> 2
                dbm >= -85 -> 1
                else -> 0
            }
        }
        return getSystemService(TelephonyManager::class.java).signalStrength?.level ?: 0
    }

    // Показываем только когда есть обычная строка состояния и шторка закрыта
    private fun barVisible(): Boolean {
        val screen = resources.displayMetrics.heightPixels
        var bar = false
        for (w in windows) {
            if (w.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
            val r = Rect()
            w.getBoundsInScreen(r)
            if (r.height() > screen / 2) return false
            if (r.top == 0 && r.width() >= resources.displayMetrics.widthPixels) bar = true
        }
        return bar
    }

    private fun update() {
        val view = bar ?: return
        val battery = getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val locale = if (prefs.on(S.russian)) Locale("ru") else Locale.ENGLISH
        val pattern = if (prefs.on(S.date)) "HH:mm  EE d" else "HH:mm"
        clock.text = SimpleDateFormat(pattern, locale).format(Date()).uppercase(locale)
        fun show(v: View, t: Toggle) { v.visibility = if (prefs.on(t)) View.VISIBLE else View.GONE }
        show(clock, S.clock)
        show(icons, S.notes)
        show(status, S.network)
        show(signal, S.signal)
        show(percent, S.percent)
        status.text = network()
        percent.text = if (prefs.on(S.russian)) "$battery ХП" else "$battery HP"
        signal.level = signalLevel()
        val current = Notes.icons.take(4)
        if (current != shownIcons) {
            shownIcons = current
            icons.removeAllViews()
            for (icon in current) {
            val image = ImageView(this).apply {
                setImageDrawable(icon.loadDrawable(this@BarService))
                setColorFilter(Color.WHITE)
            }
            icons.addView(image, LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginStart = dp(6) })
        }
        }
        val visible = barVisible()
        view.visibility = if (visible) View.VISIBLE else View.GONE
        // при выключенном экране датчик не нужен
        if (visible && getSystemService(PowerManager::class.java).isInteractive) view.start() else view.stop()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // набранный текст не читается, важен только сам факт нажатия
        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            if (prefs.on(S.kickKeys)) Kick.send(0.2f)
            return
        }
        update()
    }

    private var shaking = false
    private var lastShake = 0L
    private val shake = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val force = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
            val now = SystemClock.uptimeMillis()
            if (force < 1.5f || now - lastShake < 150) return
            lastShake = now
            Kick.send((force / 10f).coerceAtMost(1f))
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    // датчик слушаем только при включённом экране
    private fun listenShake(on: Boolean) {
        if (on == shaking) return
        val sensors = getSystemService(SensorManager::class.java)
        if (on) {
            val sensor = sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION) ?: return
            sensors.registerListener(shake, sensor, SensorManager.SENSOR_DELAY_GAME)
        } else {
            sensors.unregisterListener(shake)
        }
        shaking = on
    }
    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        listenShake(false)
        prefs.unregisterOnSharedPreferenceChangeListener(changed)
        volume?.destroy()
        charge?.destroy()
        removeBar()
        super.onDestroy()
    }
}
