package pl.multitimer

import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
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

    val needsExactAlarm = Build.VERSION.SDK_INT >= 31 && !AlarmScheduler.canScheduleExact(ctx)
    val needsFullScreen = Build.VERSION.SDK_INT >= 34 && timers.any { it.popup } &&
        !ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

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
            if (needsExactAlarm) {
                WarningBanner("Bez zgody na dokładne alarmy timery mogą się spóźniać o kilka minut.") {
                    ctx.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                            .setData(Uri.parse("package:${ctx.packageName}")),
                    )
                }
            }
            if (needsFullScreen) {
                WarningBanner("Aby okienko z wiadomością pojawiało się na zablokowanym ekranie, zezwól na powiadomienia pełnoekranowe.") {
                    ctx.startActivity(
                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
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
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(timers, key = { it.id }) { t ->
                        TimerCard(
                            t = t,
                            now = now,
                            onStart = { TimerRepository.start(t.id) },
                            onPause = { TimerRepository.pause(t.id) },
                            onReset = { TimerRepository.reset(t.id) },
                            onSound = { TimerRepository.setSound(t.id, it) },
                            onPopup = { TimerRepository.setPopup(t.id, it) },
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
                TimerRepository.add(r.settings, r.startNow)
                adding = false
            },
        )
    }

    editing?.let { original ->
        // bierzemy aktualną wersję (mogła się zmienić w tle)
        val current = timers.find { it.id == original.id }
        if (current == null) {
            LaunchedEffect(original.id) { editing = null }
        } else {
            TimerDialog(
                initial = current,
                onDismiss = { editing = null },
                onSave = { r ->
                    TimerRepository.edit(current.id, r.settings, r.applyNow)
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
private fun WarningBanner(text: String, onAllow: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onAllow) { Text("Zezwól") }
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
    onSound: (Boolean) -> Unit,
    onPopup: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val remaining = t.remainingAt(now)
    val progress = if (t.state == TimerState.IDLE) 0f
    else (1f - remaining.toFloat() / t.intervalMs.coerceAtLeast(1L)).coerceIn(0f, 1f)

    val subtitle = buildString {
        append(if (t.repeating) "co ${formatDuration(t.intervalMs)}" else "jednorazowy")
        if (t.repeating && t.firedCount > 0) append(" · ×${t.firedCount}")
        t.pendingIntervalMs?.let { append(" · potem ${formatDuration(it)}") }
        when (t.state) {
            TimerState.PAUSED -> append(" · pauza")
            TimerState.FINISHED -> append(" · koniec")
            else -> {}
        }
    }
    val dim = MaterialTheme.colorScheme.onSurfaceVariant

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 2.dp)) {
            // Nazwa + czas w jednym wierszu
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (t.repeating) {
                            Icon(AppIcons.Repeat, null, Modifier.size(14.dp), tint = dim)
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            t.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = dim, maxLines = 1)
                }
                Text(
                    formatDuration(remaining),
                    style = MaterialTheme.typography.headlineMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    color = when (t.state) {
                        TimerState.FINISHED -> MaterialTheme.colorScheme.primary
                        TimerState.PAUSED -> dim
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp, end = 8.dp).height(3.dp),
                gapSize = 0.dp,              // bez przerwy między wypełnioną a pustą częścią
                drawStopIndicator = {},      // bez kropki na prawym końcu
            )

            // Przyciski w jednym wierszu
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (t.state == TimerState.RUNNING) {
                    SmallTonalButton(AppIcons.Pause, "Pauza", onPause)
                } else {
                    SmallTonalButton(Icons.Default.PlayArrow, if (t.state == TimerState.PAUSED) "Wznów" else "Start", onStart)
                }
                SmallIconButton(Icons.Default.Refresh, "Reset", onReset, enabled = t.state != TimerState.IDLE)
                Spacer(Modifier.weight(1f))
                SmallToggle(
                    checked = t.sound, onChange = onSound,
                    on = AppIcons.VolumeUp, off = AppIcons.VolumeOff,
                    description = if (t.sound) "Dźwięk włączony" else "Dźwięk wyłączony",
                )
                SmallToggle(
                    checked = t.popup, onChange = onPopup,
                    on = AppIcons.Message, off = AppIcons.MessageOff,
                    description = if (t.popup) "Okienko włączone" else "Okienko wyłączone",
                )
                SmallIconButton(Icons.Default.Edit, "Edytuj", onEdit)
                SmallIconButton(Icons.Default.Delete, "Usuń", onDelete)
            }
        }
    }
}

@Composable
private fun SmallTonalButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        Icon(icon, contentDescription = description, Modifier.size(20.dp))
    }
}

@Composable
private fun SmallIconButton(icon: ImageVector, description: String, onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(36.dp)) {
        Icon(icon, contentDescription = description, Modifier.size(20.dp))
    }
}

@Composable
private fun SmallToggle(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    on: ImageVector,
    off: ImageVector,
    description: String,
) {
    IconToggleButton(checked = checked, onCheckedChange = onChange, modifier = Modifier.size(36.dp)) {
        Icon(
            if (checked) on else off,
            contentDescription = description,
            modifier = Modifier.size(20.dp),
            tint = if (checked) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        )
    }
}

data class TimerDialogResult(
    val settings: TimerSettings,
    val applyNow: Boolean,
    val startNow: Boolean,
)

@Composable
private fun TimerDialog(
    initial: TimerItem?,
    onDismiss: () -> Unit,
    onSave: (TimerDialogResult) -> Unit,
) {
    val ctx = LocalContext.current
    val startMs = remember { initial?.let { it.pendingIntervalMs ?: it.intervalMs } ?: (5 * 60_000L) }

    var name by remember { mutableStateOf(initial?.name ?: "") }
    var message by remember { mutableStateOf(initial?.message ?: "") }
    var h by remember { mutableStateOf((startMs / 3_600_000).toString()) }
    var m by remember { mutableStateOf(((startMs / 60_000) % 60).toString()) }
    var s by remember { mutableStateOf(((startMs / 1000) % 60).toString()) }
    var repeating by remember { mutableStateOf(initial?.repeating ?: false) }
    var sound by remember { mutableStateOf(initial?.sound ?: true) }
    var popup by remember { mutableStateOf(initial?.popup ?: true) }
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
                verticalArrangement = Arrangement.spacedBy(10.dp),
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

                SwitchRow("Wielorazowy", "Po upływie czasu odlicza od nowa", repeating) { repeating = it }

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

                Text("Po upływie czasu", style = MaterialTheme.typography.labelLarge)
                SwitchRow("Dźwięk", "Odtwórz dźwięk alarmu i wibruj", sound) { sound = it }
                SwitchRow("Okienko z wiadomością", "Pokaż okienko na ekranie", popup) { popup = it }

                if (popup) {
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text("Wiadomość (opcjonalnie)") },
                        placeholder = { Text("np. Wyjmij ciasto z piekarnika") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3,
                    )
                    if (!Settings.canDrawOverlays(ctx)) {
                        Column {
                            Text(
                                "Gdy używasz innej aplikacji, Android pokaże wiadomość jako baner. " +
                                    "Żeby zawsze było to okienko, zezwól na wyświetlanie nad innymi aplikacjami.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = {
                                ctx.startActivity(
                                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                                        .setData(Uri.parse("package:${ctx.packageName}")),
                                )
                            }) { Text("Ustawienia") }
                        }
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
                    onSave(
                        TimerDialogResult(
                            settings = TimerSettings(name, message, total, repeating, sound, popup),
                            applyNow = applyNow || !repeating,
                            startNow = startNow,
                        ),
                    )
                },
            ) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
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
