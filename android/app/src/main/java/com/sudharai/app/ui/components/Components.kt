package com.sudharai.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sudharai.app.ui.theme.SColors

@Composable
fun SheetCard(
    modifier: Modifier = Modifier,
    background: Color = SColors.Canvas,
    border: Color = SColors.Border,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = background,
        border = BorderStroke(1.dp, border),
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = SColors.Blue),
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
        else Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick, enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, SColors.Border),
    ) { Text(text, color = SColors.Blue) }
}

@Composable
fun Chip(text: String, color: Color, background: Color, modifier: Modifier = Modifier) {
    Text(
        text, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
        modifier = modifier.background(background, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun ErrorTagChip(tag: String) {
    val (c, bg, label) = when (tag) {
        "CONCEPT_GAP" -> Triple(SColors.Red, SColors.RedSoft, "Concept Gap")
        "CALCULATION_TRAP" -> Triple(SColors.Amber, SColors.AmberSoft, "Calculation Trap")
        "TIME_TRAP" -> Triple(SColors.Blue, SColors.BlueSoft, "Time Trap")
        "SKIPPED" -> Triple(SColors.TextMuted, SColors.Card, "Skipped")
        else -> Triple(SColors.Emerald, SColors.EmeraldSoft, "Correct")
    }
    Chip(label, c, bg)
}

@Composable
fun LoadingState(message: String = "Load ho raha hai...") {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = SColors.Blue)
        Spacer(Modifier.height(12.dp))
        Text(message, color = SColors.TextMuted)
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
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SheetCard(background = SColors.Card) {
            Icon(icon, null, tint = SColors.Blue, modifier = Modifier.size(40.dp).align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text(body, color = SColors.TextMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            primary?.let { (t, a) -> Spacer(Modifier.height(20.dp)); PrimaryButton(t, a) }
            secondary?.let { (t, a) ->
                Spacer(Modifier.height(8.dp))
                SecondaryButton(t, a, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
fun OfflineBanner() {
    Row(
        Modifier.fillMaxWidth().background(SColors.AmberSoft).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.CloudOff, null, tint = SColors.Amber, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Offline mode — answers saved locally, will sync automatically", color = SColors.Text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.padding(vertical = 8.dp))
}

@Composable
fun ProgressBar(fraction: Float, color: Color = SColors.Emerald, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(8.dp),
        color = color, trackColor = SColors.Border,
        strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
    )
}
