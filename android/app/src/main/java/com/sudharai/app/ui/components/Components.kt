package com.sudharai.app.ui.components

import com.sudharai.app.core.tr
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sudharai.app.ui.theme.AppTheme
import com.sudharai.app.ui.theme.Display

@Composable
fun SheetCard(
    modifier: Modifier = Modifier,
    background: Color = AppTheme.colors.surf,
    border: Color = AppTheme.colors.border,
    radius: Dp = 18.dp,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, color = background, border = BorderStroke(1.dp, border)) {
            Column(Modifier.padding(padding), content = content)
        }
    } else {
        Surface(modifier = modifier.fillMaxWidth(), shape = shape, color = background, border = BorderStroke(1.dp, border)) {
            Column(Modifier.padding(padding), content = content)
        }
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false, icon: ImageVector? = null) {
    val c = AppTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = c.priBtn, contentColor = c.onBtn, disabledContainerColor = c.border, disabledContentColor = c.muted),
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = c.onBtn, strokeWidth = 2.dp)
        else {
            if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    val c = AppTheme.colors
    OutlinedButton(
        onClick = onClick, enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, c.border),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = c.surf, contentColor = c.text),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun IconSquareButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, badge: Int = 0, size: Dp = 44.dp) {
    val c = AppTheme.colors
    Box(modifier) {
        Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = c.surf, border = BorderStroke(1.dp, c.border), modifier = Modifier.size(size)) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = label, tint = c.text, modifier = Modifier.size(20.dp)) }
        }
        if (badge > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).heightIn(min = 18.dp).widthIn(min = 18.dp)
                    .background(Color(0xFFDC2626), CircleShape).padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
            ) { Text(if (badge > 9) "9+" else "$badge", color = Color.White, style = MaterialTheme.typography.labelSmall) }
        }
    }
}

@Composable
fun BackHeader(title: String, onBack: () -> Unit, action: (@Composable RowScope.() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconSquareButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack, size = 42.dp)
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = AppTheme.colors.text, modifier = Modifier.weight(1f))
        action?.invoke(this)
    }
}

@Composable
fun Pill(text: String, color: Color, background: Color, modifier: Modifier = Modifier) {
    Text(
        text, color = color, style = MaterialTheme.typography.labelSmall,
        modifier = modifier.background(background, RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

data class TagStyle(val label: String, val color: Color, val bg: Color)

@Composable
fun tagStyle(tag: String): TagStyle {
    val c = AppTheme.colors
    return when (tag) {
        "CONCEPT_GAP" -> TagStyle("Concept Gap", c.red, c.redSoft)
        "CALCULATION_TRAP" -> TagStyle("Calculation Trap", c.am, c.amSoft)
        "TIME_TRAP" -> TagStyle("Time Trap", c.pl, c.plSoft)
        "SKIPPED" -> TagStyle("Skipped", c.muted, c.surf2)
        else -> TagStyle("Correct", c.em, c.emSoft)
    }
}

@Composable
fun ErrorTagChip(tag: String) {
    val s = tagStyle(tag)
    Pill(s.label, s.color, s.bg)
}

@Composable
fun SelectableCard(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = AppTheme.colors
    Surface(
        onClick = onClick, modifier = modifier, shape = RoundedCornerShape(16.dp),
        color = if (selected) c.priSoft else c.surf,
        border = BorderStroke(2.dp, if (selected) c.priBtn else c.border),
    ) { Column(Modifier.padding(16.dp), content = content) }
}

@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    Surface(
        onClick = onClick, modifier = modifier.heightIn(min = 40.dp), shape = RoundedCornerShape(50),
        color = if (selected) c.priBtn else c.surf, border = BorderStroke(1.dp, if (selected) c.priBtn else c.border),
    ) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
            Text(text, color = if (selected) c.onBtn else c.text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

/** Segmented control (e.g. Photo | Chat, System | Light | Dark). */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, icons: List<ImageVector?> = emptyList()) {
    val c = AppTheme.colors
    Row(modifier.fillMaxWidth().background(c.surf2, RoundedCornerShape(14.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, (value, label) ->
            val on = value == selected
            Surface(
                onClick = { onSelect(value) }, modifier = Modifier.weight(1f).height(42.dp), shape = RoundedCornerShape(11.dp),
                color = if (on) c.surf else Color.Transparent, shadowElevation = if (on) 1.dp else 0.dp,
            ) {
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    icons.getOrNull(i)?.let { Icon(it, null, Modifier.size(17.dp), tint = if (on) c.text else c.muted); Spacer(Modifier.width(6.dp)) }
                    Text(label, color = if (on) c.text else c.muted, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

@Composable
fun LoadingState(message: String = tr("Load ho raha hai...", "Loading...")) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = c.hl)
        Spacer(Modifier.height(12.dp))
        Text(message, color = c.muted)
    }
}

@Composable
fun MessageState(
    title: String,
    body: String,
    icon: ImageVector = Icons.Outlined.ErrorOutline,
    primary: Pair<String, () -> Unit>? = null,
    secondary: Pair<String, () -> Unit>? = null,
) {
    val c = AppTheme.colors
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(72.dp).background(c.priSoft, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.hlText, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = c.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, color = c.muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        primary?.let { (t, a) -> Spacer(Modifier.height(22.dp)); PrimaryButton(t, a) }
        secondary?.let { (t, a) -> Spacer(Modifier.height(8.dp)); SecondaryButton(t, a, Modifier.fillMaxWidth()) }
    }
}

@Composable
fun OfflineBanner() {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().background(c.amSoft).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.CloudOff, null, tint = c.am, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Offline mode — answers saved locally, will sync automatically", color = c.text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = AppTheme.colors.muted, modifier = modifier.padding(bottom = 8.dp))
}

@Composable
fun ProgressBar(fraction: Float, color: Color = AppTheme.colors.hl, modifier: Modifier = Modifier, height: Dp = 8.dp, track: Color = AppTheme.colors.surf2) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(fraction) { anim.animateTo(fraction.coerceIn(0f, 1f), tween(700, easing = FastOutSlowInEasing)) }
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(anim.value).clip(RoundedCornerShape(50)).background(color))
    }
}

/** Circular progress ring that animates in. */
@Composable
fun ProgressRing(
    fraction: Float, size: Dp, stroke: Dp, color: Color, track: Color,
    modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit = {},
) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(fraction) { anim.animateTo(fraction.coerceIn(0f, 1f), tween(900, easing = FastOutSlowInEasing)) }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val d = this.size.minDimension - sw
            val tl = Offset(sw / 2, sw / 2)
            drawArc(track, 0f, 360f, false, tl, Size(d, d), style = Stroke(sw))
            drawArc(color, -90f, 360f * anim.value, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun StatTile(label: String, value: String, sub: String, valueColor: Color = AppTheme.colors.text, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    SheetCard(modifier, radius = 16.dp, padding = 12.dp) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
        Text(value, fontFamily = Display, fontWeight = FontWeight.ExtraBold, color = valueColor, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
    }
}

@Composable
fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!checked) }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.text)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = c.priBtn, checkedThumbColor = c.onBtn, uncheckedTrackColor = c.surf2, uncheckedBorderColor = c.border),
        )
    }
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color, bg: Color, size: Dp = 40.dp, iconSize: Dp = 20.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).background(bg, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

fun Modifier.dashedHighlight(color: Color) = this.border(BorderStroke(1.5.dp, color), RoundedCornerShape(20.dp))

fun formatClock(sec: Int): String { val s = sec.coerceAtLeast(0); return "%02d:%02d".format(s / 60, s % 60) }

fun formatDuration(sec: Int): String {
    val m = sec / 60
    return when {
        m >= 60 -> "${m / 60}h ${m % 60}m"
        m > 0 -> "${m}m"
        else -> "${sec}s"
    }
}

// ---------------- Skeletons (shown while an API call is pending) ----------------

/** Soft moving highlight over a placeholder shape. Respects light/dark via AppTheme colors. */
@Composable
fun Modifier.shimmer(radius: androidx.compose.ui.unit.Dp = 12.dp): Modifier {
    val c = AppTheme.colors
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(
        initialValue = -1f, targetValue = 2f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1200, easing = androidx.compose.animation.core.LinearEasing)),
        label = "x",
    )
    return this
        .clip(RoundedCornerShape(radius))
        .background(c.surf2)
        .drawWithContent {
            drawContent()
            val w = size.width
            drawRect(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color.Transparent, c.surf.copy(alpha = .75f), Color.Transparent),
                    start = androidx.compose.ui.geometry.Offset(w * x - w * .5f, 0f),
                    end = androidx.compose.ui.geometry.Offset(w * x, size.height),
                ),
            )
        }
}

@Composable
fun SkeletonLine(widthFraction: Float = 1f, height: androidx.compose.ui.unit.Dp = 14.dp, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(widthFraction).height(height).shimmer(6.dp))
}

@Composable
fun SkeletonBlock(height: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, radius: androidx.compose.ui.unit.Dp = 20.dp) {
    Box(modifier.fillMaxWidth().height(height).shimmer(radius))
}

/** A card-shaped placeholder: title line, two text lines, optional chip row. */
@Composable
fun SkeletonCard(lines: Int = 2, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    Column(
        modifier.fillMaxWidth().background(c.surf, RoundedCornerShape(20.dp)).border(1.dp, c.border, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).shimmer(12.dp)); Spacer(Modifier.width(12.dp))
            SkeletonLine(.55f, 16.dp)
        }
        repeat(lines) { i -> SkeletonLine(if (i == lines - 1) .7f else 1f) }
    }
}

@Composable
private fun SkeletonColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(AppTheme.colors.bg).padding(18.dp).semantics { contentDescription = tr("Load ho raha hai", "Loading") },
        verticalArrangement = Arrangement.spacedBy(14.dp), content = content,
    )
}

@Composable
fun DashboardSkeleton() = SkeletonColumn {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { SkeletonLine(.6f, 22.dp); SkeletonLine(.35f) }
        Box(Modifier.size(44.dp).shimmer(14.dp)); Spacer(Modifier.width(8.dp)); Box(Modifier.size(44.dp).shimmer(14.dp))
    }
    SkeletonBlock(120.dp)
    SkeletonBlock(96.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f).height(84.dp).shimmer(18.dp)); Box(Modifier.weight(1f).height(84.dp).shimmer(18.dp))
    }
    SkeletonCard(3)
    SkeletonCard(2)
}

@Composable
fun ListSkeleton(rows: Int = 6, header: Boolean = true) = SkeletonColumn {
    if (header) { SkeletonLine(.45f, 22.dp); Spacer(Modifier.height(4.dp)) }
    repeat(rows) { SkeletonCard(2) }
}

@Composable
fun ProfileSkeleton() = SkeletonColumn {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(64.dp).shimmer(22.dp)); Spacer(Modifier.width(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { SkeletonLine(.5f, 20.dp); SkeletonLine(.7f) }
    }
    SkeletonBlock(110.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { repeat(2) { Box(Modifier.weight(1f).height(80.dp).shimmer(18.dp)) } }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { repeat(2) { Box(Modifier.weight(1f).height(80.dp).shimmer(18.dp)) } }
    SkeletonBlock(160.dp)
}

@Composable
fun QuestionSkeleton() = SkeletonColumn {
    Row { SkeletonLine(.3f, 18.dp); Spacer(Modifier.weight(1f)); Box(Modifier.width(80.dp).height(30.dp).shimmer(15.dp)) }
    SkeletonLine(1f, 6.dp)
    Spacer(Modifier.height(6.dp))
    SkeletonLine(1f, 18.dp); SkeletonLine(.9f, 18.dp); SkeletonLine(.5f, 18.dp)
    Spacer(Modifier.height(6.dp))
    repeat(4) { SkeletonBlock(56.dp, radius = 16.dp) }
}

/** Small inline placeholder rows for a section that is still loading inside a loaded screen. */
@Composable
fun InlineSkeleton(rows: Int = 2) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { repeat(rows) { SkeletonCard(1) } }
}
