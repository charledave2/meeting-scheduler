package com.example.meetingscheduler

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.roundToInt
import androidx.core.content.res.ResourcesCompat
import java.io.File
import java.io.FileOutputStream

internal data class AssignmentSlip(
    val name: String,
    val assistant: String,
    val date: String,
    val partNumber: String,
    val hall: String
)

private const val PAGE_WIDTH = 595
private const val PAGE_HEIGHT = 842
private const val IMAGE_WIDTH = 2480
private const val IMAGE_HEIGHT = 3508

private fun renderSlipImage(context: Context, canvas: Canvas, assignment: AssignmentSlip) {
    val regular = checkNotNull(ResourcesCompat.getFont(context, R.font.scheduler_regular))
    val bold = checkNotNull(ResourcesCompat.getFont(context, R.font.scheduler_bold))
    val ink = Color.rgb(27, 35, 29)
    val forest = Color.rgb(45, 95, 61)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val note = "The source material and study point for your assignment can be found in the Life and Ministry Meeting Workbook. Please review the instructions for the part as outlined in Instructions for Our Christian Life and Ministry Meeting (S-38)."
    canvas.drawColor(Color.WHITE)

    fun text(value: String, x: Float, y: Float, size: Float, width: Float, strong: Boolean = false, color: Int = ink) {
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.typeface = if (strong) bold else regular
        paint.textSize = size
        val measured = paint.measureText(value)
        if (measured > width && measured > 0f) paint.textSize = (size * width / measured).coerceAtLeast(6f)
        canvas.drawText(value, x, y, paint)
    }

    fun field(label: String, value: String, x: Float, y: Float, width: Float, height: Float, maxLines: Int) {
        text(label, x + 7f, y + 14f, 9.4f, 60f, strong = true)
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = regular
            color = ink
            textSize = 9.4f
        }
        val valueText = value.replace(Regex("\\s+"), " ").trim()
        if (valueText.isNotEmpty()) {
            val available = (width - 86f).roundToInt()
            fun layout(ellipsize: Boolean): StaticLayout =
                StaticLayout.Builder.obtain(valueText, 0, valueText.length, valuePaint, available)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setIncludePad(false)
                    .apply {
                        if (ellipsize) {
                            setMaxLines(maxLines)
                            setEllipsize(TextUtils.TruncateAt.END)
                        }
                    }
                    .build()

            var wrapped = layout(ellipsize = false)
            while ((wrapped.lineCount > maxLines || wrapped.height > height - 4f) && valuePaint.textSize > 7f) {
                valuePaint.textSize = (valuePaint.textSize - 0.4f).coerceAtLeast(7f)
                wrapped = layout(ellipsize = false)
            }
            if (wrapped.lineCount > maxLines) wrapped = layout(ellipsize = true)
            canvas.save()
            canvas.translate(x + 73f, y + (height - wrapped.height) / 2f)
            wrapped.draw(canvas)
            canvas.restore()
        }
        paint.color = Color.rgb(207, 211, 207)
        paint.strokeWidth = 0.6f
        canvas.drawLine(x + 68f, y + height, x + width - 8f, y + height, paint)
    }

    fun check(label: String, active: Boolean, x: Float, y: Float) {
        paint.style = Paint.Style.STROKE
        paint.color = forest
        paint.strokeWidth = 0.9f
        canvas.drawRect(x, y - 9f, x + 10f, y + 1f, paint)
        if (active) {
            paint.strokeWidth = 1.6f
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            val tick = android.graphics.Path().apply {
                moveTo(x + 2.1f, y - 4.0f)
                lineTo(x + 4.3f, y - 1.6f)
                lineTo(x + 8.1f, y - 6.6f)
            }
            canvas.drawPath(tick, paint)
            paint.strokeCap = Paint.Cap.BUTT
            paint.strokeJoin = Paint.Join.MITER
        }
        paint.style = Paint.Style.FILL
        text(label, x + 17f, y, 9f, 110f)
    }

    fun slip(slip: AssignmentSlip, x: Float, y: Float) {
        val w = 266f
        text("OUR CHRISTIAN LIFE AND MINISTRY", x + 10f, y + 23f, 11f, w - 20f, strong = true)
        text("MEETING ASSIGNMENT", x + 50f, y + 39f, 11f, w - 60f, strong = true)
        field("Name:", slip.name, x, y + 48f, w, 25f, maxLines = 2)
        // The Assistant line intentionally stays empty when no partner is assigned.
        field("Assistant:", slip.assistant, x, y + 77f, w, 25f, maxLines = 2)
        field("Date:", slip.date, x, y + 106f, w, 21f, maxLines = 1)
        field("Part no.:", slip.partNumber, x, y + 131f, w, 42f, maxLines = 3)
        text("To be given in:", x + 7f, y + 188f, 10f, w - 15f, strong = true)
        check("Main Hall", slip.hall == "Main Hall", x + 20f, y + 210f)
        check("Second Hall", slip.hall == "Second Hall", x + 20f, y + 229f)
        text("Note to student:", x + 7f, y + 263f, 8.5f, w - 14f, strong = true)
        var line = ""
        var lineY = y + 277f
        paint.typeface = regular
        paint.textSize = 7.6f
        for (word in note.split(" ")) {
            val candidate = if (line.isEmpty()) word else line + " " + word
            if (paint.measureText(candidate) > w - 15f) {
                text(line, x + 7f, lineY, 7.6f, w - 14f)
                lineY += 10.2f
                line = word
                paint.typeface = regular
                paint.textSize = 7.6f
            } else line = candidate
        }
        if (line.isNotEmpty()) text(line, x + 7f, lineY, 7.6f, w - 14f)
        text("S-89-E  ·  ${context.getString(R.string.app_name)}", x + 7f, y + 365f, 7f, w - 14f, color = forest)
    }

    // A full-size portrait slip on one A4 canvas, with even margins.
    canvas.save()
    canvas.scale(2.05f, 2.05f)
    slip(assignment, 12f, 8f)
    canvas.restore()
}

internal fun createAssignmentSlipsImages(context: Context, slips: List<AssignmentSlip>, weekStart: String): List<File> {
    require(slips.isNotEmpty()) { context.getString(R.string.ui_assign_participants_before_creating_assignment_slips) }
    val directory = File(context.cacheDir, "exports").apply { mkdirs() }
    return slips.mapIndexed { index, slip ->
        val bitmap = Bitmap.createBitmap(IMAGE_WIDTH, IMAGE_HEIGHT, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.scale(IMAGE_WIDTH.toFloat() / PAGE_WIDTH, IMAGE_HEIGHT.toFloat() / PAGE_HEIGHT)
            renderSlipImage(context, canvas, slip)
            val output = File(directory, "assignment-slip-" + weekStart + "-" + (index + 1) + ".png")
            FileOutputStream(output).use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            output
        } finally {
            bitmap.recycle()
        }
    }
}
