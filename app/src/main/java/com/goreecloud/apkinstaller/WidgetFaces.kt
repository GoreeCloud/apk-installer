package com.goreecloud.apkinstaller

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.widget.RemoteViews

/** Draws the approved widgets. Colors live in resources, so light and dark follow the home screen by themselves. */
internal class WidgetFaces(private val context: Context) {
    private val fontScale = context.resources.configuration.fontScale
    private fun views(layout: Int) = RemoteViews(context.packageName, layout)
    private fun RemoteViews.show(id: Int, shown: Boolean) = setViewVisibility(id, if (shown) View.VISIBLE else View.GONE)

    fun message(face: WidgetFace, room: WidgetRoom, act: (WidgetAct) -> PendingIntent?): RemoteViews {
        val field = face.ground == WidgetGround.FIELD
        val shape = shapeFor(room, fontScale)
        val slim = shape == WidgetShape.SLIM
        val small = shape == WidgetShape.SMALL
        val v = views(when (shape) {
            WidgetShape.WIDE -> if (field) R.layout.widget_wide_field else R.layout.widget_wide_paper
            WidgetShape.NARROW -> if (field) R.layout.widget_narrow_field else R.layout.widget_narrow_paper
            WidgetShape.SMALL -> if (field) R.layout.widget_small_field else R.layout.widget_small_paper
            WidgetShape.SLIM -> if (field) R.layout.widget_slim_field else R.layout.widget_slim_paper
            WidgetShape.LARGE_TEXT -> if (field) R.layout.widget_large_text_field else R.layout.widget_large_text_paper
        })
        v.setImageViewResource(R.id.widget_box, when (face.box) {
            WidgetBox.SCAN -> R.drawable.widget_box_field_scan
            WidgetBox.SOLID -> R.drawable.widget_box_field_solid
            WidgetBox.DONE -> if (slim) R.drawable.widget_box_done_slim else R.drawable.widget_box_done
            WidgetBox.FAILED -> if (slim) R.drawable.widget_box_failed_slim else R.drawable.widget_box_failed
            WidgetBox.WIRE -> R.drawable.widget_box_wire
        })
        // A scanned box lies behind the line. A whole or empty one stands in front of it.
        val front = face.box == WidgetBox.SCAN || face.box == WidgetBox.FAILED
        v.show(R.id.widget_beam_front, front)
        v.show(R.id.widget_beam_back, !front)
        if (!field) {
            val beam = when {
                face.bad -> R.color.widget_bad
                face.box == WidgetBox.WIRE -> R.color.widget_beam_idle
                else -> R.color.widget_line
            }
            v.setImageViewResource(if (front) R.id.widget_beam_front else R.id.widget_beam_back, beam)
        }
        v.setTextViewText(R.id.widget_title, if (small) face.smallTitle else face.title)
        val words = when {
            small -> face.brief
            slim -> face.slim
            shape == WidgetShape.LARGE_TEXT -> face.largeDetail
            else -> face.detail
        }
        val red = face.bad && face.box == WidgetBox.FAILED
        val go = small && !field && !red && face.button != null && face.box == WidgetBox.WIRE
        for ((id, shown) in listOf(R.id.widget_detail to (!red && !go), R.id.widget_detail_bad to red, R.id.widget_detail_go to go)) {
            v.show(id, shown)
            if (shown) v.setTextViewText(id, words)
        }
        val roomForButton = !small && (!slim || room.width >= 260)
        val label = if (slim || shape == WidgetShape.LARGE_TEXT) face.slimButton else face.button
        v.show(R.id.widget_button, roomForButton && label != null)
        v.show(R.id.widget_busy, roomForButton && face.busy)
        if (roomForButton && label != null) {
            v.setTextViewText(R.id.widget_button, label)
            act(face.act)?.let { v.setOnClickPendingIntent(R.id.widget_button, it) }
        }
        // Without a button, the whole widget does what the button would do.
        act(if (roomForButton) WidgetAct.OPEN_APP else face.act)?.let { v.setOnClickPendingIntent(android.R.id.background, it) }
        return v
    }

    fun list(lines: List<WidgetLine>, room: WidgetRoom, icon: (String) -> Bitmap?, open: (Long?) -> PendingIntent?): RemoteViews {
        val shape = shapeFor(room, fontScale)
        if (shape == WidgetShape.SMALL) return newest(lines.first(), icon, open)
        val large = fontScale >= 1.3f && room.height >= 100
        // A narrow place has room for the name or the time. A tap shows both.
        val narrow = room.width < 300
        val v = views(R.layout.widget_list)
        v.removeAllViews(R.id.widget_rows)
        val shown = lines.take(rowsFor(room, fontScale))
        shown.forEachIndexed { i, line ->
            val row = views(if (large) R.layout.widget_row_large_text else R.layout.widget_row)
            row.setTextViewText(R.id.widget_title, line.title)
            detail(row, line, if (!large) (if (narrow) line.brief else line.detail) else if (line.packageName == null) line.detail else if (line.done) "Installed" else "Not installed")
            if (!large) { row.show(R.id.widget_time, !narrow); row.setTextViewText(R.id.widget_time, line.at) }
            picture(row, line, icon)
            row.setImageViewResource(R.id.widget_tick, if (line.done) R.drawable.widget_tick_ok else R.drawable.widget_tick_no)
            row.setContentDescription(R.id.widget_tick, if (line.done) "Installed" else "Not installed")
            row.show(R.id.widget_rule, i < shown.lastIndex)
            open(line.time)?.let { row.setOnClickPendingIntent(R.id.widget_row, it) }
            v.addView(R.id.widget_rows, row)
        }
        open(null)?.let { v.setOnClickPendingIntent(android.R.id.background, it) }
        return v
    }

    private fun newest(line: WidgetLine, icon: (String) -> Bitmap?, open: (Long?) -> PendingIntent?): RemoteViews {
        val v = views(R.layout.widget_last_small)
        v.setTextViewText(R.id.widget_title, line.title)
        detail(v, line, if (line.done || line.packageName == null) line.detail else "Not installed")
        v.setTextViewText(R.id.widget_time, line.at)
        picture(v, line, icon)
        v.setImageViewResource(R.id.widget_mark, if (line.done) R.drawable.widget_mark_ok else R.drawable.widget_mark_no)
        v.setContentDescription(R.id.widget_mark, if (line.done) "Installed" else "Not installed")
        open(line.time)?.let { v.setOnClickPendingIntent(android.R.id.background, it) }
        return v
    }

    private fun detail(v: RemoteViews, line: WidgetLine, words: String) {
        v.show(R.id.widget_detail, line.done)
        v.show(R.id.widget_detail_bad, !line.done)
        v.setTextViewText(if (line.done) R.id.widget_detail else R.id.widget_detail_bad, words)
    }

    private fun picture(v: RemoteViews, line: WidgetLine, icon: (String) -> Bitmap?) {
        val bitmap = line.packageName?.let(icon)
        v.show(R.id.widget_letter, line.packageName != null && bitmap == null)
        v.show(R.id.widget_icon, line.packageName == null || bitmap != null)
        when {
            line.packageName == null -> v.setImageViewResource(R.id.widget_icon, R.drawable.widget_hidden)
            bitmap != null -> v.setImageViewBitmap(R.id.widget_icon, rounded(bitmap))
            else -> v.setTextViewText(R.id.widget_letter, line.title.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?")
        }
    }
}

/** The same corners as in the app. Widgets can't clip a picture on every Android version. */
internal fun rounded(source: Bitmap): Bitmap {
    val plain = if (source.config == Bitmap.Config.HARDWARE) source.copy(Bitmap.Config.ARGB_8888, false) else source
    val out = Bitmap.createBitmap(plain.width, plain.height, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = BitmapShader(plain, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    val corner = plain.width * 0.275f
    Canvas(out).drawRoundRect(0f, 0f, plain.width.toFloat(), plain.height.toFloat(), corner, corner, paint)
    return out
}
