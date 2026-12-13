package ua.fiolet

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast

// Холст для своего виджета: рисунок, текст и картинки
class DrawActivity : Activity() {
    private lateinit var pad: Pad

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pad = Pad(this)
        fun button(title: String, action: () -> Unit) = Button(this).apply {
            text = title.uppercase()
            setOnClickListener { action() }
        }
        fun row(vararg buttons: Button) = LinearLayout(this).apply {
            buttons.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(24, 24, 24, 24)
            addView(pad, LinearLayout.LayoutParams(-1, -2))
            addView(row(
                button("Кисть") { pad.eraser = false },
                button("Ластик") { pad.eraser = true },
                button("Толщина") { pad.size = if (pad.size >= 40f) 6f else pad.size * 2 },
            ))
            addView(row(
                button("Текст") { askText() },
                button("Картинка") {
                    startActivityForResult(
                        Intent(Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 1
                    )
                },
            ))
            addView(row(
                button("Отменить") { pad.undo() },
                button("Очистить") { pad.clear() },
                button("Сохранить") { save() },
            ))
        })
    }

    private fun askText() {
        val input = EditText(this)
        AlertDialog.Builder(this).setTitle("ЧТО НАПИСАТЬ?").setView(input)
            .setPositiveButton("ДАЛЬШЕ") { _, _ ->
                pad.text = input.text.toString().uppercase()
                Toast.makeText(this, "НАЖМИ НА ХОЛСТ, КУДА ПОСТАВИТЬ", Toast.LENGTH_SHORT).show()
            }.show()
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        val uri: Uri = data?.data ?: return
        if (result != RESULT_OK) return
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 960)
        }
        pad.picture = contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
        Toast.makeText(this, "НАЖМИ НА ХОЛСТ, КУДА ПОСТАВИТЬ", Toast.LENGTH_SHORT).show()
    }

    private fun save() {
        Widgets.drawing(this).outputStream().use {
            pad.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        Widgets.refresh(this, true)
        Toast.makeText(this, "СОХРАНЕНО В ВИДЖЕТ", Toast.LENGTH_SHORT).show()
        finish()
    }

    class Pad(context: Context) : View(context) {
        var bitmap: Bitmap = Bitmap.createBitmap(960, 480, Bitmap.Config.ARGB_8888)
            private set
        private var canvas = Canvas(bitmap)
        private val history = ArrayDeque<Bitmap>()
        var eraser = false
        var size = 10f
        var text: String? = null
        var picture: Bitmap? = null
        private var lastX = 0f
        private var lastY = 0f

        init {
            canvas.drawColor(PINK)
            val file = Widgets.drawing(context)
            if (file.exists()) {
                BitmapFactory.decodeFile(file.path)?.let { canvas.drawBitmap(it, 0f, 0f, null) }
            }
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            setMeasuredDimension(w, w / 2)
        }

        override fun onDraw(c: Canvas) {
            c.drawBitmap(bitmap, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), null)
        }

        private fun remember() {
            history.addLast(bitmap.copy(Bitmap.Config.ARGB_8888, false))
            if (history.size > 15) history.removeFirst()
        }

        fun undo() {
            val previous = history.removeLastOrNull() ?: return
            canvas.drawBitmap(previous, 0f, 0f, null)
            invalidate()
        }

        fun clear() {
            remember()
            canvas.drawColor(PINK)
            invalidate()
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            val x = e.x * bitmap.width / width
            val y = e.y * bitmap.height / height
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (eraser) PINK else Color.WHITE
                strokeWidth = if (eraser) size * 3 else size
                strokeCap = Paint.Cap.SQUARE
            }
            if (e.action == MotionEvent.ACTION_DOWN) {
                parent.requestDisallowInterceptTouchEvent(true)
                remember()
                val t = text
                val p = picture
                if (t != null) {
                    paint.color = Color.WHITE
                    paint.textSize = size * 6
                    paint.textAlign = Paint.Align.CENTER
                    paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    canvas.drawText(t, x, y, paint)
                    text = null
                } else if (p != null) {
                    val w = 360f
                    val h = w * p.height / p.width
                    canvas.drawBitmap(p, null, RectF(x - w / 2, y - h / 2, x + w / 2, y + h / 2), null)
                    picture = null
                } else {
                    canvas.drawCircle(x, y, paint.strokeWidth / 2, paint)
                }
            } else if (e.action == MotionEvent.ACTION_MOVE) {
                canvas.drawLine(lastX, lastY, x, y, paint)
            }
            lastX = x
            lastY = y
            invalidate()
            return true
        }
    }
}
