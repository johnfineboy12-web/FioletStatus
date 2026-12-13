package ua.fiolet

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

// Полоски связи одной высоты, каждая следующая толще предыдущей
class SignalView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val widths = floatArrayOf(1.5f, 2.5f, 3.5f, 4.5f)
    private val gap = 2f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    var level = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val total = widths.sum() + gap * (widths.size - 1)
        setMeasuredDimension((total * density).toInt(), (11 * density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        var x = 0f
        widths.forEachIndexed { i, w ->
            // пустые деления полупрозрачные
            paint.color = if (i < level) Color.WHITE else Color.argb(90, 255, 255, 255)
            canvas.drawRect(x, 0f, x + w * density, height.toFloat(), paint)
            x += (w + gap) * density
        }
    }
}
