package pl.multitimer

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimersScreen() {
    val timers by TimerRepository.timers.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(200)
        }
    }

    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TimerItem?>(null) }
    var deleting by remember { mutableStateOf<TimerItem?>(null) }
    val ctx = LocalContext.current

    Scaffold(
        topBar = { TopAppBar(title = { Text("Timery") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Nowy timer") },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (!AlarmScheduler.canScheduleExact(ctx) && Build.VERSION.SDK_INT >= 31) {
                ExactAlarmBanner {
                    ctx.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                            .setData(Uri.parse("package:${ctx.packageName}")),
                    )
                }
            }
            if (timers.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Brak timerów.\nDodaj pierwszy przyciskiem „Nowy timer”.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(timers, key = { it.id }) { t ->
                        TimerCard(
                            t = t,
                            now = now,
                            onStart = { TimerRepository.start(t.id) },
                            onPause = { TimerRepository.pause(t.id) },
                            onReset = { TimerRepository.reset(t.id) },
                            onEdit = { editing = t },
                            onDelete = { deleting = t },
                        )
                    }
                }
            }
        }
    }

    if (adding) {
        TimerDialog(
            initial = null,
            onDismiss = { adding = false },
            onSave = { r ->
                TimerRepository.add(r.name, r.intervalMs, r.repeating, r.startNow)
                adding = false
            },
        )
    }

    editing?.let { original ->
        // bierzemy aktualną wersję (mogła się zmienić w tle)
        val current = timers.find { it.id == original.id }
        if (current == null) {
            editing = null
        } else {
            TimerDialog(
                initial = current,
                onDismiss = { editing = null },
                onSave = { r ->
                    TimerRepository.edit(current.id, r.name, r.intervalMs, r.repeating, r.applyNow)
                    editing = null
                },
            )
        }
    }

    deleting?.let { t ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Usunąć timer?") },
            text = { Text("„${t.displayName}” zostanie usunięty.") },
            confirmButton = {
                TextButton(onClick = { TimerRepository.delete(t.id); deleting = null }) { Text("Usuń") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Anuluj") } },
        )
    }
}

@Composable
private fun ExactAlarmBanner(onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Bez zgody na dokładne alarmy timery mogą się spóźniać o kilka minut.",
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onClick) { Text("Zezwól") }
        }
    }
}

@Composable
private fun TimerCard(
    t: TimerItem,
    now: Long,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val remaining = t.remainingAt(now)
    val progress = if (t.state == TimerState.IDLE) 0f
    else (1f - remaining.toFloat() / t.intervalMs.coerceAtLeast(1L)).coerceIn(0f, 1f)

    val subtitle = buildString {
        append(if (t.repeating) "Co ${formatDuration(t.intervalMs)}" else "Jednorazowy · ${formatDuration(t.intervalMs)}")
        if (t.repeating && t.firedCount > 0) append(" · powtórzeń: ${t.firedCount}")
        t.pendingIntervalMs?.let { append(" · od następnego cyklu: ${formatDuration(it)}") }
        when (t.state) {
            TimerState.PAUSED -> append(" · pauza")
            TimerState.FINISHED -> append(" · zakończony")
            else -> {}
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        t.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = "Edytuj") }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Usuń") }
            }

            Text(
                formatDuration(remaining),
                style = MaterialTheme.typography.displayMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                color = if (t.state == TimerState.FINISHED) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.size(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (t.state) {
                    TimerState.RUNNING -> FilledTonalButton(onClick = onPause) { Text("Pauza") }
                    TimerState.PAUSED -> Button(onClick = onStart) { Text("Wznów") }
                    else -> Button(onClick = onStart) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text("Start")
                    }
                }
                OutlinedButton(onClick = onReset, enabled = t.state != TimerState.IDLE) {
                    Icon(Icons.Default.Refresh, contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text("Reset")
                }
            }
        }
    }
}

data class TimerDialogResult(
    val name: String,
    val intervalMs: Long,
    val repeating: Boolean,
    val applyNow: Boolean,
    val startNow: Boolean,
)

@Composable
private fun TimerDialog(
    initial: TimerItem?,
    onDismiss: () -> Unit,
    onSave: (TimerDialogResult) -> Unit,
) {
    val startMs = initial?.let { it.pendingIntervalMs ?: it.intervalMs } ?: 5 * 60_000L

    var name by remember { mutableStateOf(initial?.name ?: "") }
    var h by remember { mutableStateOf((startMs / 3_600_000).toString()) }
    var m by remember { mutableStateOf(((startMs / 60_000) % 60).toString()) }
    var s by remember { mutableStateOf(((startMs / 1000) % 60).toString()) }
    var repeating by remember { mutableStateOf(initial?.repeating ?: false) }
    var applyNow by remember { mutableStateOf(true) }
    var startNow by remember { mutableStateOf(true) }

    val total = (h.toLongOrNull() ?: 0L) * 3_600_000L +
        (m.toLongOrNull() ?: 0L) * 60_000L +
        (s.toLongOrNull() ?: 0L) * 1000L
    val active = initial?.isActive == true
    val intervalChanged = initial != null && total != startMs

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nowy timer" else "Edytuj timer") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nazwa (opcjonalnie)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("Odstęp czasu", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(h, { h = it }, "godz", Modifier.weight(1f))
                    NumberField(m, { m = it }, "min", Modifier.weight(1f))
                    NumberField(s, { s = it }, "sek", Modifier.weight(1f))
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(1, 5, 10, 15, 30, 60).forEach { min ->
                        SuggestionChip(
                            onClick = { h = (min / 60).toString(); m = (min % 60).toString(); s = "0" },
                            label = { Text(if (min < 60) "$min min" else "1 h") },
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Wielorazowy")
                        Text(
                            "Po upływie czasu odlicza od nowa",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = repeating, onCheckedChange = { repeating = it })
                }

                if (active && intervalChanged) {
                    if (repeating) {
                        Text("Kiedy zastosować nowy odstęp?", style = MaterialTheme.typography.labelLarge)
                        RadioRow("Od razu – w bieżącym cyklu", applyNow) { applyNow = true }
                        RadioRow("Od następnego cyklu", !applyNow) { applyNow = false }
                    } else {
                        Text(
                            "Nowy odstęp obowiązuje od razu – czas, który już upłynął, się liczy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (initial == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = startNow, onCheckedChange = { startNow = it })
                        Text("Uruchom od razu")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = total > 0,
                onClick = {
                    onSave(TimerDialogResult(name, total, repeating, applyNow || !repeating, startNow))
                },
            ) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> if (v.length <= 3 && v.all { it.isDigit() }) onChange(v) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
private fun RadioRow(text: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(text)
    }
}
