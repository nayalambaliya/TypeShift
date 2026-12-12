package com.nayal.aikeyboard.data

import com.nayal.aikeyboard.domain.ActivityItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar

/** Recent transformations, newest first. JSON in app-private storage, capped, saved off the main thread. */
class ActivityRepository(private val file: File?) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _items = MutableStateFlow<List<ActivityItem>>(emptyList())
    val items: StateFlow<List<ActivityItem>> = _items.asStateFlow()
    private var saveJob: Job? = null
    @Volatile private var seeded = false

    init {
        // Merge rather than assign: anything added before the file finished loading is kept.
        if (file != null) scope.launch {
            val loaded = load(file)
            if (!seeded) _items.update { current -> (current + loaded).distinctBy { it.id }.take(CAPACITY) }
        }
    }

    fun add(item: ActivityItem) {
        _items.update { (listOf(item) + it).take(CAPACITY) }
        scheduleSave()
    }

    fun delete(id: String) {
        _items.update { list -> list.filterNot { it.id == id } }
        scheduleSave()
    }

    fun clear() {
        _items.value = emptyList()
        scheduleSave()
    }

    /** Replaces everything (screenshots / demo only; never persisted). */
    fun seed(items: List<ActivityItem>) {
        seeded = true
        _items.value = items
    }

    private fun scheduleSave() {
        val target = file ?: return
        if (seeded) return
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(400)
            val arr = JSONArray()
            _items.value.forEach { arr.put(it.toJson()) }
            runCatching {
                val tmp = File(target.parentFile, target.name + ".tmp")
                tmp.writeText(arr.toString())
                tmp.renameTo(target)
            }
        }
    }

    private fun load(f: File): List<ActivityItem> = runCatching {
        if (!f.exists()) return emptyList()
        val arr = JSONArray(f.readText())
        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.toItem() }
    }.getOrDefault(emptyList())

    companion object {
        const val CAPACITY = 300

        fun todayCount(items: List<ActivityItem>): Int {
            val start = startOfDay(System.currentTimeMillis())
            return items.count { it.succeeded && it.timestamp >= start }
        }

        fun topCommandIds(items: List<ActivityItem>, limit: Int): List<String> =
            items.filter { it.succeeded }.groupingBy { it.commandId }.eachCount()
                .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(limit).map { it.key }

        fun grouped(items: List<ActivityItem>, query: String): List<Pair<Long, List<ActivityItem>>> {
            val q = query.trim().lowercase()
            val filtered = if (q.isEmpty()) items else items.filter {
                it.commandTitle.lowercase().contains(q) || it.original.lowercase().contains(q) ||
                    (it.result?.lowercase()?.contains(q) ?: false) || (it.appLabel?.lowercase()?.contains(q) ?: false)
            }
            return filtered.groupBy { startOfDay(it.timestamp) }.toSortedMap(compareByDescending { it }).map { it.key to it.value }
        }

        fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}

private fun ActivityItem.toJson() = JSONObject().apply {
    put("id", id); put("timestamp", timestamp); put("commandId", commandId); put("commandTitle", commandTitle)
    appLabel?.let { put("appLabel", it) }
    put("source", source.name); put("original", original)
    result?.let { put("result", it) }
    errorMessage?.let { put("errorMessage", it) }
    durationMs?.let { put("durationMs", it) }
}

private fun JSONObject.toItem(): ActivityItem? = runCatching {
    ActivityItem(
        id = getString("id"),
        timestamp = getLong("timestamp"),
        commandId = getString("commandId"),
        commandTitle = getString("commandTitle"),
        appLabel = optString("appLabel").ifBlank { null },
        source = ActivityItem.Source.entries.firstOrNull { it.name == optString("source") } ?: ActivityItem.Source.Typed,
        original = getString("original"),
        result = if (has("result")) getString("result") else null,
        errorMessage = if (has("errorMessage")) getString("errorMessage") else null,
        durationMs = if (has("durationMs")) getLong("durationMs") else null,
    )
}.getOrNull()
