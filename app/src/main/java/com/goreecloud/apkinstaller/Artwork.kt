package com.goreecloud.apkinstaller

import android.animation.ValueAnimator
import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal data class ParcelInk(val top: Color, val left: Color, val right: Color, val line: Color, val beam: Color)

/** Moss tones from GoreeCloud UI, for use on the deep green field. */
internal val fieldInk = ParcelInk(Color(0xFFD5F3D9), Color(0xFFA9E0B3), Color(0xFF7DBE8B), Color(0xFFD5F3D9), Color.White)

@Composable
internal fun surfaceInk(): ParcelInk {
    val c = MaterialTheme.colorScheme
    return ParcelInk(c.primaryContainer, c.primary.copy(alpha = 0.72f), c.primary, c.primary, c.onSurface)
}

/**
 * The app's emblem: a parcel that is solid above the scan line and see-through below it.
 * While [scanning], the line sweeps the parcel. It stays still when animations are off.
 */
@Composable
internal fun Parcel(ink: ParcelInk, modifier: Modifier = Modifier, scanning: Boolean = false, problem: Boolean = false) {
    val level = if (scanning && remember { ValueAnimator.areAnimatorsEnabled() }) {
        val sweep = rememberInfiniteTransition(label = "scan")
        val value by sweep.animateFloat(-0.72f, 0.78f,
            infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "level")
        value
    } else 0.1f
    Canvas(modifier.clearAndSetSemantics { }) { parcel(ink, level, problem) }
}

private fun DrawScope.parcel(ink: ParcelInk, level: Float, problem: Boolean) {
    val r = size.minDimension * 0.42f
    val c = center
    fun at(x: Float, y: Float) = Offset(c.x + x * r, c.y + y * r)
    val side = 0.866f
    fun face(p: List<Offset>) = Path().apply {
        moveTo(p[0].x, p[0].y); p.drop(1).forEach { lineTo(it.x, it.y) }; close()
    }
    val beamY = c.y + level * r
    val stroke = Stroke(r * 0.042f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    clipRect(bottom = beamY) {
        drawPath(face(listOf(at(0f, -1f), at(side, -0.5f), at(0f, 0f), at(-side, -0.5f))), ink.top)
        drawPath(face(listOf(at(-side, -0.5f), at(0f, 0f), at(0f, 1f), at(-side, 0.5f))), ink.left)
        drawPath(face(listOf(at(side, -0.5f), at(side, 0.5f), at(0f, 1f), at(0f, 0f))), ink.right)
        // The tape runs over the lid and down the front.
        drawPath(face(listOf(at(-0.53f, -0.694f), at(-0.337f, -0.806f), at(0.53f, -0.306f), at(0.337f, -0.194f))), ink.left)
        drawPath(face(listOf(at(0.337f, -0.194f), at(0.53f, -0.306f), at(0.53f, 0f), at(0.337f, 0.111f))), ink.left)
    }
    clipRect(top = beamY) {
        listOf(at(0f, -1f) to at(side, -0.5f), at(side, -0.5f) to at(side, 0.5f), at(side, 0.5f) to at(0f, 1f),
            at(0f, 1f) to at(-side, 0.5f), at(-side, 0.5f) to at(-side, -0.5f), at(-side, -0.5f) to at(0f, -1f),
            at(-side, -0.5f) to at(0f, 0f), at(side, -0.5f) to at(0f, 0f), at(0f, 0f) to at(0f, 1f))
            .forEach { (a, b) -> drawLine(ink.line, a, b, stroke.width, StrokeCap.Round) }
        // What the scan finds: lines of a manifest on one side, a key on the other.
        listOf(Triple(-0.66f, 0.02f, 0.44f), Triple(-0.66f, 0.2f, 0.3f), Triple(-0.66f, 0.38f, 0.4f)).forEach { (x, y, w) ->
            drawLine(ink.line, at(x, y), at(x + w, y + w * 0.577f), stroke.width * 1.5f, StrokeCap.Round)
        }
        if (problem) {
            // A cross in place of the key: the scan found something wrong.
            drawLine(ink.beam, at(0.31f, 0.3f), at(0.556f, 0.546f), stroke.width * 1.6f, StrokeCap.Round)
            drawLine(ink.beam, at(0.556f, 0.3f), at(0.31f, 0.546f), stroke.width * 1.6f, StrokeCap.Round)
            return@clipRect
        }
        val ring = at(0.32f, 0.46f)
        drawCircle(ink.line, r * 0.13f, ring, style = stroke)
        drawLine(ink.line, at(0.435f, 0.394f), at(0.7f, 0.241f), stroke.width, StrokeCap.Round)
        drawLine(ink.line, at(0.6f, 0.3f), at(0.6f, 0.42f), stroke.width, StrokeCap.Round)
    }
    drawLine(ink.beam.copy(alpha = 0.22f), Offset(c.x - r * 1.12f, beamY), Offset(c.x + r * 1.12f, beamY), r * 0.17f, StrokeCap.Round)
    drawLine(ink.beam, Offset(c.x - r * 1.12f, beamY), Offset(c.x + r * 1.12f, beamY), r * 0.05f, StrokeCap.Round)
}

/** An app's own icon, or its first letter when no safe image is available. Decorative only. */
@Composable
internal fun AppIcon(bitmap: Bitmap?, label: String, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size * 0.24f)
    Box(modifier.size(size).clip(shape).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        if (bitmap != null) Image(remember(bitmap) { bitmap.asImageBitmap() }, null, Modifier.size(size))
        else Box(Modifier.size(size).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Text(label.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?",
                style = if (size >= 64.dp) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}
