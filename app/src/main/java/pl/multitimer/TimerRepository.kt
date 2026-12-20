package pl.multitimer

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray

/**
 * Jedno źródło prawdy o timerach. Stan trzymany w SharedPreferences (JSON),
 * a odliczanie w tle realizuje AlarmManager — aplikacja nie musi być otwarta.
 * Wszystkie metody wywoływane są z wątku głównego (UI i BroadcastReceiver).
 */
object TimerRepository {
    private const val PREFS = "timers"
    private const val KEY_LIST = "list"
    private const val KEY_NEXT_ID = "next_id"

    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences

    private val _timers = MutableStateFlow<List<TimerItem>>(emptyList())
    val timers: StateFlow<List<TimerItem>> = _timers

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _timers.value = load()
    }

    private fun now() = System.currentTimeMillis()

    private fun load(): List<TimerItem> {
        val raw = prefs.getString(KEY_LIST, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { TimerItem.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    private fun save(list: List<TimerItem>) {
        _timers.value = list
        val arr = JSONArray().apply { list.forEach { put(it.toJson()) } }
        prefs.edit().putString(KEY_LIST, arr.toString()).apply()
    }

    private fun update(id: Long, transform: (TimerItem) -> TimerItem): TimerItem? {
        val old = _timers.value.find { it.id == id } ?: return null
        val new = transform(old)
        save(_timers.value.map { if (it.id == id) new else it })
        sync(new)
        return new
    }

    /** Ustawia albo kasuje alarm zgodnie ze stanem timera. */
    private fun sync(t: TimerItem) {
        if (t.state == TimerState.RUNNING) AlarmScheduler.schedule(app, t.id, t.endAt)
        else AlarmScheduler.cancel(app, t.id)
    }

    // ---------------------------------------------------------------- akcje

    fun add(s: TimerSettings, startNow: Boolean) {
        val id = prefs.getLong(KEY_NEXT_ID, 1L)
        prefs.edit().putLong(KEY_NEXT_ID, id + 1).apply()
        val t = TimerItem(
            id = id,
            name = s.name.trim(),
            intervalMs = s.intervalMs,
            repeating = s.repeating,
            sound = s.sound,
            popup = s.popup,
            message = s.message.trim(),
        )
        save(_timers.value + t)
        if (startNow) start(id)
    }

    fun setSound(id: Long, on: Boolean) = update(id) { it.copy(sound = on) }

    fun setPopup(id: Long, on: Boolean) = update(id) { it.copy(popup = on) }

    fun find(id: Long): TimerItem? = _timers.value.find { it.id == id }

    /** Start od zera (IDLE/FINISHED) albo wznowienie po pauzie. */
    fun start(id: Long) = update(id) { t ->
        val n = now()
        val fresh = t.state == TimerState.IDLE || t.state == TimerState.FINISHED
        val remaining = if (fresh) t.intervalMs else t.remainingMs
        t.copy(
            state = TimerState.RUNNING,
            endAt = n + remaining,
            cycleStartAt = n - (t.intervalMs - remaining),
            remainingMs = remaining,
            firedCount = if (fresh) 0 else t.firedCount,
        )
    }

    fun pause(id: Long) = update(id) { t ->
        if (t.state != TimerState.RUNNING) t
        else t.copy(state = TimerState.PAUSED, remainingMs = (t.endAt - now()).coerceAtLeast(0L))
    }

    fun reset(id: Long) = update(id) { t ->
        AlarmSoundService.stop(app, id)
        t.copy(
            state = TimerState.IDLE,
            remainingMs = t.intervalMs,
            pendingIntervalMs = null,
            firedCount = 0,
        )
    }

    fun delete(id: Long) {
        AlarmScheduler.cancel(app, id)
        Notifications.cancel(app, id)
        save(_timers.value.filterNot { it.id == id })
    }

    /**
     * Edycja nazwy, typu i odstępu — także w trakcie odliczania.
     *
     * @param applyNow true  -> nowy odstęp obowiązuje już w bieżącym cyklu
     *                          (czas, który upłynął, liczy się; jeśli już przekroczony – timer odpala od razu)
     *                 false -> bieżący cykl kończy się po staremu, nowy odstęp od następnego cyklu
     *                          (tylko dla timerów wielorazowych)
     */
    fun edit(id: Long, s: TimerSettings, applyNow: Boolean) =
        update(id) { t ->
            val newIntervalMs = s.intervalMs
            val repeating = s.repeating
            val base = t.copy(
                name = s.name.trim(),
                message = s.message.trim(),
                repeating = repeating,
                sound = s.sound,
                popup = s.popup,
            )
            val n = now()
            when {
                !t.isActive -> base.copy(
                    intervalMs = newIntervalMs,
                    remainingMs = newIntervalMs,
                    pendingIntervalMs = null,
                )

                newIntervalMs == (t.pendingIntervalMs ?: t.intervalMs) -> base

                applyNow || !repeating -> {
                    val elapsed = if (t.state == TimerState.RUNNING) n - t.cycleStartAt
                    else t.intervalMs - t.remainingMs
                    val remaining = (newIntervalMs - elapsed).coerceAtLeast(0L)
                    base.copy(
                        intervalMs = newIntervalMs,
                        pendingIntervalMs = null,
                        remainingMs = remaining,
                        endAt = if (t.state == TimerState.RUNNING) n + remaining else t.endAt,
                    )
                }

                else -> base.copy(
                    pendingIntervalMs = if (newIntervalMs == t.intervalMs) null else newIntervalMs,
                )
            }
        }

    // ------------------------------------------------- wywoływane przez alarm

    /** Zwraca timer po obsłużeniu (do powiadomienia) albo null, jeśli alarm był nieaktualny. */
    fun onFired(id: Long): TimerItem? {
        val t = _timers.value.find { it.id == id } ?: return null
        if (t.state != TimerState.RUNNING) return null
        val n = now()
        if (n < t.endAt - 1000L) {            // alarm z nieaktualnym czasem — przestaw
            sync(t)
            return null
        }
        return update(id) {
            if (it.repeating) {
                val interval = it.pendingIntervalMs ?: it.intervalMs
                // normalnie kolejny cykl startuje dokładnie od końca poprzedniego (bez dryfu);
                // jeśli telefon "przespał" cały cykl, liczymy od teraz
                val start = if (it.endAt + interval <= n) n else it.endAt
                it.copy(
                    intervalMs = interval,
                    pendingIntervalMs = null,
                    cycleStartAt = start,
                    endAt = start + interval,
                    remainingMs = interval,
                    firedCount = it.firedCount + 1,
                )
            } else {
                it.copy(state = TimerState.FINISHED, remainingMs = 0L, firedCount = it.firedCount + 1)
            }
        }
    }

    /** Po restarcie telefonu / aktualizacji aplikacji alarmy trzeba ustawić ponownie. */
    fun rescheduleAll() {
        val n = now()
        _timers.value.filter { it.state == TimerState.RUNNING }.forEach {
            AlarmScheduler.schedule(app, it.id, maxOf(it.endAt, n))
        }
    }
}
