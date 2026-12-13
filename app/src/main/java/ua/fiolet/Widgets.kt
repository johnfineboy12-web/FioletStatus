package ua.fiolet

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.BatteryManager
import android.widget.RemoteViews
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Каждый виджет это картинка с острыми углами и прозрачным отступом вокруг
abstract class PinkWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        Widgets.refresh(context, true)
}

class ScreenTimeWidget : PinkWidget()
class ClockWidget : PinkWidget()
class BatteryWidget : PinkWidget()
class DateWidget : PinkWidget()
class DrawWidget : PinkWidget()

object Widgets {
    val all = listOf(
        ScreenTimeWidget::class.java to "ОКНО ВРЕМЯ.EXE",
        ClockWidget::class.java to "ГЛИТЧ-ЧАСЫ",
        BatteryWidget::class.java to "БАТАРЕЯ-ЗДОРОВЬЕ",
        DateWidget::class.java to "ДАТА С ПОМЕХАМИ",
        DrawWidget::class.java to "МОЙ РИСУНОК",
    )
    private var last = ""

    fun drawing(context: Context) = File(context.filesDir, "drawing.png")
    // отдельный рисунок для живых обоев
    fun wallDrawing(context: Context) = File(context.filesDir, "wallpaper.png")

    fun refresh(context: Context, force: Boolean) {
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val battery = context.getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        // перерисовываем только когда что-то изменилось
        val state = "$time $battery"
        if (!force && state == last) return
        last = state
        val manager = AppWidgetManager.getInstance(context)
        for ((type, _) in all) {
            val ids = manager.getAppWidgetIds(ComponentName(context, type))
            if (ids.isEmpty()) continue
            val bitmap = when (type) {
                ScreenTimeWidget::class.java -> window(ScreenTime.today(context))
                ClockWidget::class.java -> clock(time)
                BatteryWidget::class.java -> health(battery)
                DateWidget::class.java -> date()
                else -> picture(context)
            }
            val views = RemoteViews(context.packageName, R.layout.widget)
            views.setImageViewBitmap(R.id.image, bitmap)
            val click = if (type == DrawWidget::class.java) {
                PendingIntent.getActivity(
                    context, 1, Intent(context, DrawActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                val update = Intent(context, type)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                PendingIntent.getBroadcast(
                    context, 0, update,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            }
            views.setOnClickPendingIntent(R.id.image, click)
            manager.updateAppWidget(ids, views)
        }
    }

    private fun paint(color: Int = Color.WHITE, size: Float = 40f) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

    private fun base(): Pair<Bitmap, Canvas> {
        val bitmap = Bitmap.createBitmap(480, 240, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(PINK)
        return bitmap to canvas
    }

    private fun window(value: String): Bitmap {
        val (b, c) = base()
        val line = paint().apply { style = Paint.Style.STROKE; strokeWidth = 6f }
        c.drawRect(3f, 3f, 477f, 237f, line)
        c.drawLine(0f, 62f, 480f, 62f, line)
        c.drawText("ВРЕМЯ.EXE", 24f, 45f, paint(size = 36f).apply { textAlign = Paint.Align.LEFT })
        c.drawText("×", 445f, 48f, paint(size = 52f))
        c.drawText(value, 240f, 188f, paint(size = 110f))
        return b
    }

    private fun clock(time: String): Bitmap {
        val (b, c) = base()
        c.drawText(time, 230f, 162f, paint(Color.argb(110, 255, 255, 255), 130f))
        c.drawText(time, 252f, 152f, paint(Color.argb(110, 255, 255, 255), 130f))
        c.drawText(time, 240f, 157f, paint(size = 130f))
        val pink = paint(PINK)
        c.drawRect(20f, 118f, 230f, 126f, pink)
        c.drawRect(270f, 146f, 460f, 152f, paint())
        c.drawRect(40f, 190f, 130f, 198f, paint())
        return b
    }

    private fun health(percent: Int): Bitmap {
        val (b, c) = base()
        c.drawText("$percent ХП", 240f, 90f, paint(size = 60f))
        val fill = paint()
        val line = paint().apply { style = Paint.Style.STROKE; strokeWidth = 4f }
        val full = (percent + 9) / 10
        for (i in 0 until 10) {
            val x = 26f + i * 43.5f
            c.drawRect(x, 130f, x + 34f, 195f, if (i < full) fill else line)
        }
        return b
    }

    private fun date(): Bitmap {
        val (b, c) = base()
        val ru = Locale("ru")
        val day = SimpleDateFormat("EEEE", ru).format(Date()).uppercase(ru)
        c.drawText(day, 240f, 108f, paint(size = if (day.length > 9) 60f else 72f))
        c.drawText(SimpleDateFormat("dd.MM", ru).format(Date()), 240f, 188f, paint(size = 60f))
        c.drawRect(0f, 82f, 480f, 88f, paint(PINK))
        c.drawRect(30f, 130f, 140f, 137f, paint())
        c.drawRect(360f, 165f, 450f, 177f, paint())
        c.drawRect(70f, 205f, 120f, 212f, paint())
        return b
    }

    private fun picture(context: Context): Bitmap {
        val file = drawing(context)
        if (file.exists()) {
            val options = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeFile(file.path, options)?.let { return it }
        }
        val (b, c) = base()
        c.drawText("НАЖМИ И РИСУЙ", 240f, 134f, paint(size = 46f))
        return b
    }
}
