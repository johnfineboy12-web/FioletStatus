package ua.fiolet

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Icon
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

// Настройки: цвет шторки и отступ по бокам (dp)
private const val COLOR = "#FF4FA3"
private const val SIDE_DP = 20
private const val HEIGHT_DP = 24

class BarService : AccessibilityService() {
    private var bar: BallsBar? = null
    private var shownIcons: List<Icon>? = null
    private lateinit var clock: TextView
    private lateinit var icons: LinearLayout
    private lateinit var status: TextView
    private lateinit var signal: SignalView
    private lateinit var percent: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            update()
            if (getSystemService(PowerManager::class.java).isInteractive) {
                ScreenTimeWidget.refresh(this@BarService)
            }
            handler.postDelayed(this, 2000)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onServiceConnected() {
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
            setBackgroundColor(Color.parseColor(COLOR))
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
            -1, dp(HEIGHT_DP),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP
            y = (height - dp(HEIGHT_DP)) / 2
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        getSystemService(WindowManager::class.java).addView(view, params)
        bar = view
        handler.post(tick)
    }

    private fun network(): String {
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "Нет сети"
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Вайфай"
        return when (getSystemService(TelephonyManager::class.java).dataNetworkType) {
            TelephonyManager.NETWORK_TYPE_NR -> "5Г"
            TelephonyManager.NETWORK_TYPE_LTE -> "ЛТЕ"
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_UMTS -> "3Г"
            TelephonyManager.NETWORK_TYPE_EDGE -> "Е"
            else -> "Сеть"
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
        clock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        status.text = network()
        percent.text = "$battery%"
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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = update()
    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        bar?.stop()
        bar?.let { getSystemService(WindowManager::class.java).removeView(it) }
        super.onDestroy()
    }
}
