package app.mauzi.player.ui

import android.media.audiofx.Equalizer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mauzi.player.MauziViewModel
import app.mauzi.player.playback.EqualizerHolder

@Composable
fun EqualizerScreen(vm: MauziViewModel) {
    val eq by EqualizerHolder.equalizer.collectAsStateWithLifecycle()
    val sleepEndsAt by vm.sleepEndsAt.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Text("Equalizer", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))

        val equalizer = eq
        if (equalizer == null) {
            Text(
                "The equalizer appears once a song is playing. Some phones don't offer one.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            EqualizerControls(equalizer, vm)
        }

        Spacer(Modifier.height(32.dp))
        Text("Sleep timer", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            if (sleepEndsAt != null) "A timer is running." else "Pause the music automatically after:",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 30, 60).forEach { minutes ->
                FilledTonalButton(onClick = { vm.setSleepTimer(minutes) }) { Text("$minutes min") }
            }
        }
        if (sleepEndsAt != null) {
            TextButton(onClick = { vm.setSleepTimer(null) }) { Text("Turn timer off") }
        }
    }
}

@Composable
private fun EqualizerControls(eq: Equalizer, vm: MauziViewModel) {
    val bands = eq.numberOfBands.toInt()
    val range = eq.bandLevelRange
    val min = range[0].toInt()
    val max = range[1].toInt()

    var enabled by remember(eq) { mutableStateOf(safeEnabled(eq)) }
    val levels = remember(eq) {
        mutableStateListOf<Int>().apply {
            for (band in 0 until bands) add(safeLevel(eq, band))
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("On", modifier = Modifier.weight(1f))
        Switch(
            checked = enabled,
            onCheckedChange = { on ->
                enabled = on
                try {
                    eq.enabled = on
                } catch (e: Exception) {
                    // The equalizer was released by the system; ignore.
                }
                vm.saveEq(levels.toList(), on)
            },
        )
    }

    for (band in 0 until bands) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = frequencyLabel(eq, band),
                modifier = Modifier.width(64.dp),
                style = MaterialTheme.typography.bodySmall,
            )
            Slider(
                value = levels[band].toFloat(),
                onValueChange = { value ->
                    val level = value.toInt().coerceIn(min, max)
                    levels[band] = level
                    try {
                        eq.setBandLevel(band.toShort(), level.toShort())
                    } catch (e: Exception) {
                        // ignore, see above
                    }
                },
                onValueChangeFinished = { vm.saveEq(levels.toList(), enabled) },
                valueRange = min.toFloat()..max.toFloat(),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "%+.0f dB".format(levels[band] / 100f),
                modifier = Modifier.width(56.dp),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    TextButton(
        onClick = {
            for (band in 0 until bands) {
                val flat = 0.coerceIn(min, max)
                levels[band] = flat
                try {
                    eq.setBandLevel(band.toShort(), flat.toShort())
                } catch (e: Exception) {
                    // ignore
                }
            }
            vm.saveEq(levels.toList(), enabled)
        },
    ) { Text("Reset to flat") }
}

private fun safeEnabled(eq: Equalizer): Boolean =
    try {
        eq.enabled
    } catch (e: Exception) {
        false
    }

private fun safeLevel(eq: Equalizer, band: Int): Int =
    try {
        eq.getBandLevel(band.toShort()).toInt()
    } catch (e: Exception) {
        0
    }

private fun frequencyLabel(eq: Equalizer, band: Int): String {
    val hz = try {
        eq.getCenterFreq(band.toShort()) / 1000
    } catch (e: Exception) {
        0
    }
    return if (hz >= 1000) "%.1f kHz".format(hz / 1000f) else "$hz Hz"
}
