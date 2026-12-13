package dev.krist.shieldremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.krist.shieldremote.features.SleepTimer
import dev.krist.shieldremote.features.SleepTimerState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ticks once a second while composed. */
@Composable
fun rememberNowTicker(active: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) {
        while (active) { now = System.currentTimeMillis(); delay(1_000) }
    }
    return now
}

fun clockTime(wall: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(wall))

/** Small countdown chip shown under the top bar while a sleep timer is armed. */
@Composable
fun SleepTimerChip(timer: SleepTimerState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (!timer.active) return
    val now = rememberNowTicker(true)
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Palette.Surface)
            .border(1.dp, Palette.Accent.copy(alpha = 0.45f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Bedtime, "Sleep timer", tint = Palette.AccentSoft, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            "Sleep in ${SleepTimer.formatRemaining(timer.remainingMs(now))} · ${clockTime(timer.endsAt)}",
            color = Palette.Text, style = MaterialTheme.typography.labelLarge,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(
    timer: SleepTimerState,
    onStart: (Int) -> Unit,
    onExtend: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    inSheet: Boolean = true,
) {
    val content: @Composable () -> Unit = { SleepTimerContent(timer, onStart, onExtend, onCancel, onDismiss) }
    if (inSheet) ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Palette.Surface) { content() }
    else Box(Modifier.fillMaxWidth().background(Palette.Surface)) { content() }
}

@Composable
private fun SleepTimerContent(timer: SleepTimerState, onStart: (Int) -> Unit, onExtend: () -> Unit, onCancel: () -> Unit, onDismiss: () -> Unit) {
    var custom by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Bedtime, null, tint = Palette.AccentSoft, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
            Text("Sleep timer", style = MaterialTheme.typography.titleLarge, color = Palette.Text)
        }
        Spacer(Modifier.height(4.dp))
        Text("Pauses playback, then puts the TV to sleep. Works with every app.", color = Palette.TextDim, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))

        if (timer.active) {
            val now = rememberNowTicker(true)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.SurfaceHi).padding(16.dp),
            ) {
                Text(SleepTimer.formatRemaining(timer.remainingMs(now)), color = Palette.Text, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                Text("Sleeps at ${clockTime(timer.endsAt)}", color = Palette.TextDim, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetButton("+15 min", Palette.Accent, Modifier.weight(1f)) { onExtend() }
                SheetButton("Cancel timer", Palette.Danger, Modifier.weight(1f)) { onCancel(); onDismiss() }
            }
            Spacer(Modifier.height(18.dp))
            Text("Or start a new timer", color = Palette.TextDim, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
        }

        val rows = SleepTimer.PRESETS.chunked(3)
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { m ->
                    Box(
                        Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(16.dp)).background(Palette.SurfaceHi)
                            .clickable { onStart(m); onDismiss() },
                        contentAlignment = Alignment.Center,
                    ) { Text("$m min", color = Palette.Text, style = MaterialTheme.typography.titleMedium) }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = custom,
                onValueChange = { v -> custom = v.filter { it.isDigit() }.take(3) },
                label = { Text("Custom minutes") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                colors = fieldColors(),
                shape = RoundedCornerShape(16.dp),
            )
            Spacer(Modifier.width(10.dp))
            val m = custom.toIntOrNull()
            val ok = m != null && m in SleepTimer.MIN_MINUTES..SleepTimer.MAX_MINUTES
            TextButton(enabled = ok, onClick = { if (m != null) { onStart(m); onDismiss() } }) {
                Text("Start", color = if (ok) Palette.Accent else Palette.TextDim)
            }
        }
    }
}

@Composable
private fun SheetButton(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(48.dp).clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = 0.16f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = color, style = MaterialTheme.typography.labelLarge) }
}
