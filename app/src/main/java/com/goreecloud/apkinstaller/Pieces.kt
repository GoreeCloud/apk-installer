package com.goreecloud.apkinstaller

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.goreecloud.ui.material3.GoreeAccent
import com.goreecloud.ui.material3.GoreeCloudExpressiveTheme
import com.goreecloud.ui.material3.GoreeCloudTheme

/** GoreeCloud UI with this product's Moss accent and a tighter, heavier heading style. */
@Composable
internal fun InstallerTheme(dark: Boolean, content: @Composable () -> Unit) {
    GoreeCloudExpressiveTheme(darkTheme = dark, accent = GoreeAccent.Moss) {
        val base = MaterialTheme.typography
        fun TextStyle.tight(weight: FontWeight = FontWeight.SemiBold) = copy(fontWeight = weight, letterSpacing = (-0.02).em)
        MaterialTheme(typography = base.copy(
            displaySmall = base.displaySmall.tight().copy(fontSize = 34.sp, lineHeight = 40.sp),
            headlineLarge = base.headlineLarge.tight(), headlineMedium = base.headlineMedium.tight(),
            headlineSmall = base.headlineSmall.tight(), titleLarge = base.titleLarge.tight(),
            titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)), content = content)
    }
}

/** The deep green field behind the emblem. White text on it passes contrast in both themes. */
internal val fieldColor: Color @Composable get() =
    if (MaterialTheme.colorScheme.background.red < 0.5f) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.primary

@Composable
internal fun PageTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
}

@Composable
internal fun GroupTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(top = 28.dp, bottom = 6.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun Soft(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyMedium, align: TextAlign? = null) {
    Text(text, modifier, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = align)
}

@Composable
internal fun GlyphButton(glyph: ImageVector, label: String, onClick: () -> Unit, tint: Color = LocalContentColor.current) {
    IconButton(onClick) { Icon(glyph, label, tint = tint) }
}

/** The one main action of a screen. */
@Composable
internal fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
                        glyph: ImageVector? = null, colors: ButtonColors = ButtonDefaults.buttonColors()) {
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled, shape = CircleShape, colors = colors) {
        if (glyph != null) { Icon(glyph, null, Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)) }
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun SecondButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, glyph: ImageVector? = null) {
    OutlinedButton(onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), shape = CircleShape) {
        if (glyph != null) { Icon(glyph, null, Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)) }
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

internal val FindingLevel.glyph: ImageVector get() = when (this) {
    FindingLevel.STOP -> Glyphs.Stop
    FindingLevel.CHECK -> Glyphs.Caution
    FindingLevel.NOTE -> Glyphs.Info
    FindingLevel.GOOD -> Glyphs.Check
}
internal val FindingLevel.color: Color @Composable get() = when (this) {
    FindingLevel.STOP -> GoreeCloudTheme.colors.negative
    FindingLevel.CHECK -> GoreeCloudTheme.colors.warning
    FindingLevel.NOTE -> MaterialTheme.colorScheme.onSurfaceVariant
    FindingLevel.GOOD -> GoreeCloudTheme.colors.positive
}
/** Spoken before the title, so the color and symbol are never the only signal. */
internal val FindingLevel.spoken: String get() = when (this) {
    FindingLevel.STOP -> "Problem"
    FindingLevel.CHECK -> "Check"
    FindingLevel.NOTE -> "Note"
    FindingLevel.GOOD -> "Good"
}

@Composable
internal fun FindingRow(f: Finding) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(f.level.glyph, f.level.spoken, Modifier.size(24.dp), tint = f.level.color)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(f.title, style = MaterialTheme.typography.titleMedium)
            Soft(f.detail)
        }
    }
}

/** A flat row that opens in place. */
@Composable
internal fun Fold(glyph: ImageVector, title: String, summary: String, startOpen: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(startOpen) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "fold")
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }
            .semantics { stateDescription = if (open) "Open" else "Closed" }.heightIn(min = 72.dp).padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(glyph, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (summary.isNotEmpty()) Soft(summary)
            }
            Icon(Glyphs.Down, null, Modifier.size(22.dp).rotate(turn), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(open) {
            Column(Modifier.fillMaxWidth().padding(start = 40.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Name and value on one line, stacked when the text is large or the screen is narrow. */
@Composable
internal fun Fact(name: String, value: String) {
    val large = LocalDensity.current.fontScale > 1.3f
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 260.dp && !large) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Soft(name, Modifier.weight(0.45f))
            SelectionContainer(Modifier.weight(0.55f)) { Text(value, Modifier.fillMaxWidth(), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium) }
        } else Column {
            Soft(name)
            SelectionContainer { Text(value, style = MaterialTheme.typography.bodyLarge) }
        }
    }
}

/** A fingerprint in readable groups of four. Copying gives the same groups. */
@Composable
internal fun Print(hash: String) {
    SelectionContainer {
        Text(hash.chunked(4).joinToString(" "), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
    }
}

@Composable
internal fun SearchField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    OutlinedTextField(value, { onChange(it.take(100)) }, modifier.fillMaxWidth(), singleLine = true, shape = CircleShape,
        placeholder = { Text(label) }, leadingIcon = { Icon(Glyphs.Search, null) },
        trailingIcon = if (value.isEmpty()) null else ({ GlyphButton(Glyphs.Close, "Clear search", { onChange("") }) }))
}

@Composable
internal fun AppRow(icon: @Composable () -> Unit, title: String, detail: String, onClick: (() -> Unit)?, trailing: @Composable () -> Unit = {}) {
    Row((if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).fillMaxWidth().heightIn(min = 72.dp)
        .padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        icon()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Soft(detail)
        }
        trailing()
    }
}

/** For empty, waiting and error states: emblem, one line of what happened, one of what to do. */
@Composable
internal fun Moment(title: String, detail: String, modifier: Modifier = Modifier, scanning: Boolean = false, problem: Boolean = false) {
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Parcel(if (problem) surfaceInk().copy(beam = GoreeCloudTheme.colors.negative) else surfaceInk(), Modifier.size(168.dp), scanning, problem)
        Spacer(Modifier.height(20.dp))
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Soft(detail, style = MaterialTheme.typography.bodyLarge, align = TextAlign.Center)
    }
}
