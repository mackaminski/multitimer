package pl.multitimer

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontFamily

/**
 * Okienko z wiadomością pokazywane po upływie czasu timera
 * (także na zablokowanym ekranie). Gdy kilka timerów skończy się naraz,
 * okienka pojawiają się po kolei.
 */
class AlertActivity : ComponentActivity() {

    private val queue = mutableStateListOf<Long>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enqueue(intent)
        setContent {
            AppTheme {
                val id = queue.firstOrNull()
                val t = id?.let { TimerRepository.find(it) }
                if (id == null) {
                    LaunchedEffect(Unit) { finish() }
                } else if (t == null) {
                    LaunchedEffect(id) { dismiss(id) }
                } else {
                    AlertDialog(
                        onDismissRequest = { dismiss(id) },
                        title = { Text(t.displayName) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    formatDuration(t.intervalMs),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontFamily = FontFamily.Monospace,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(Notifications.messageText(t))
                            }
                        },
                        confirmButton = { TextButton(onClick = { dismiss(id) }) { Text("OK") } },
                        dismissButton = if (t.repeating && t.isActive) {
                            {
                                TextButton(onClick = {
                                    TimerRepository.reset(id)
                                    dismiss(id)
                                }) { Text("Zatrzymaj timer") }
                            }
                        } else null,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        enqueue(intent)
    }

    private fun enqueue(intent: Intent?) {
        val id = intent?.getLongExtra(EXTRA_ID, -1L) ?: -1L
        if (id >= 0 && id !in queue) queue.add(id)
    }

    /** Zamyka okienko i powiadomienie (co wycisza też dźwięk). */
    private fun dismiss(id: Long) {
        Notifications.cancel(this, id)
        queue.remove(id)
        if (queue.isEmpty()) finish()
    }

    companion object {
        private const val EXTRA_ID = "timer_id"

        fun intent(ctx: Context, id: Long): Intent =
            Intent(ctx, AlertActivity::class.java)
                .setAction("pl.multitimer.ALERT.$id")
                .putExtra(EXTRA_ID, id)
    }
}
