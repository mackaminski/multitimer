package pl.multitimer

import org.json.JSONObject
import java.util.Locale

enum class TimerState { IDLE, RUNNING, PAUSED, FINISHED }

/**
 * Jeden timer.
 *
 * @param intervalMs        długość bieżącego cyklu
 * @param repeating         true = wielorazowy (po upływie czasu startuje od nowa)
 * @param cycleStartAt      (RUNNING) "wirtualny" moment startu bieżącego cyklu (uwzględnia pauzy)
 * @param endAt             (RUNNING) moment, w którym cykl się kończy
 * @param remainingMs       (PAUSED) ile zostało do końca cyklu
 * @param pendingIntervalMs nowy odstęp, który wejdzie w życie od następnego cyklu
 * @param firedCount        ile razy timer już "zadzwonił"
 * @param sound             odtwarzaj dźwięk po upływie czasu
 * @param popup             pokaż okienko z wiadomością po upływie czasu
 * @param message           opcjonalna treść wiadomości w okienku/powiadomieniu
 */
data class TimerItem(
    val id: Long,
    val name: String,
    val intervalMs: Long,
    val repeating: Boolean,
    val sound: Boolean = true,
    val popup: Boolean = true,
    val message: String = "",
    val state: TimerState = TimerState.IDLE,
    val cycleStartAt: Long = 0L,
    val endAt: Long = 0L,
    val remainingMs: Long = intervalMs,
    val pendingIntervalMs: Long? = null,
    val firedCount: Int = 0,
) {
    val displayName: String get() = name.ifBlank { "Timer $id" }

    val isActive: Boolean get() = state == TimerState.RUNNING || state == TimerState.PAUSED

    fun remainingAt(now: Long): Long = when (state) {
        TimerState.RUNNING -> (endAt - now).coerceAtLeast(0L)
        TimerState.PAUSED -> remainingMs
        TimerState.IDLE -> intervalMs
        TimerState.FINISHED -> 0L
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("interval", intervalMs)
        put("repeating", repeating)
        put("sound", sound)
        put("popup", popup)
        put("message", message)
        put("state", state.name)
        put("cycleStart", cycleStartAt)
        put("endAt", endAt)
        put("remaining", remainingMs)
        pendingIntervalMs?.let { put("pending", it) }
        put("fired", firedCount)
    }

    companion object {
        fun fromJson(o: JSONObject) = TimerItem(
            id = o.getLong("id"),
            name = o.optString("name", ""),
            intervalMs = o.getLong("interval"),
            repeating = o.optBoolean("repeating", false),
            sound = o.optBoolean("sound", true),
            popup = o.optBoolean("popup", true),
            message = o.optString("message", ""),
            state = runCatching { TimerState.valueOf(o.getString("state")) }.getOrDefault(TimerState.IDLE),
            cycleStartAt = o.optLong("cycleStart", 0L),
            endAt = o.optLong("endAt", 0L),
            remainingMs = o.optLong("remaining", o.getLong("interval")),
            pendingIntervalMs = if (o.has("pending")) o.getLong("pending") else null,
            firedCount = o.optInt("fired", 0),
        )
    }
}

/** Ustawienia edytowane w okienku dodawania/edycji timera. */
data class TimerSettings(
    val name: String,
    val message: String,
    val intervalMs: Long,
    val repeating: Boolean,
    val sound: Boolean,
    val popup: Boolean,
)

/** 65_000 -> "01:05", 3_725_000 -> "1:02:05" (sekundy zaokrąglane w górę). */
fun formatDuration(ms: Long): String {
    val total = (ms.coerceAtLeast(0L) + 999L) / 1000L
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.ROOT, "%02d:%02d", m, s)
}
