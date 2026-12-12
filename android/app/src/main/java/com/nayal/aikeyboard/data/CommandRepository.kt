package com.nayal.aikeyboard.data

import android.content.Context
import androidx.core.content.edit
import com.nayal.aikeyboard.domain.Command
import com.nayal.aikeyboard.domain.CommandCategory
import com.nayal.aikeyboard.domain.CustomCommandRecord
import com.nayal.aikeyboard.domain.TriggerParser
import com.nayal.aikeyboard.generated.CommandCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Built-in commands (generated) + the user's custom commands (v1 `custom_commands` JSON). */
class CommandRepository(context: Context) {
    private val prefs = context.getSharedPreferences(SettingsRepository.PREFS, Context.MODE_PRIVATE)
    private val _custom = MutableStateFlow(load())
    val custom: StateFlow<List<CustomCommandRecord>> = _custom.asStateFlow()

    @Volatile private var cachedParser: Pair<List<CustomCommandRecord>, TriggerParser>? = null

    val builtins: List<Command> get() = CommandCatalog.builtins
    val all: List<Command> get() = builtins + _custom.value.map { it.toCommand() }

    /** Parser over the current command set (rebuilt only when custom commands change). */
    val parser: TriggerParser
        get() {
            val records = _custom.value
            cachedParser?.let { (r, p) -> if (r === records) return p }
            return TriggerParser(all).also { cachedParser = records to it }
        }

    val defaultCommand: Command get() = builtins.first { it.id == CommandCatalog.DEFAULT_COMMAND_ID }

    fun command(id: String): Command? = all.firstOrNull { it.id == id }

    fun sections(query: String = ""): List<Pair<CommandCategory, List<Command>>> {
        val q = query.trim().lowercase()
        fun matches(c: Command) = q.isEmpty() || c.title.lowercase().contains(q) ||
            c.trigger.contains(q) || c.subtitle.lowercase().contains(q)
        val result = CommandCatalog.categories.mapNotNull { cat ->
            builtins.filter { it.categoryId == cat.id && matches(it) }.takeIf { it.isNotEmpty() }?.let { cat to it }
        }.toMutableList()
        val mine = _custom.value.map { it.toCommand() }.filter(::matches)
        if (mine.isNotEmpty()) result.add(0, CommandCategory.Custom to mine)
        return result
    }

    fun save(record: CustomCommandRecord) {
        val list = _custom.value.toMutableList()
        val i = list.indexOfFirst { it.id == record.id }
        if (i >= 0) list[i] = record else list.add(record)
        persist(list)
    }

    fun delete(id: String) = persist(_custom.value.filterNot { it.id == id })

    private fun persist(list: List<CustomCommandRecord>) {
        _custom.value = list
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("trigger", it.trigger).put("name", it.name).put("prompt", it.prompt)) }
        prefs.edit { putString(KEY, arr.toString()) }
    }

    private fun load(): List<CustomCommandRecord> = try {
        val arr = JSONArray(prefs.getString(KEY, "[]") ?: "[]")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            CustomCommandRecord(
                id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                trigger = o.getString("trigger").lowercase(),
                name = o.getString("name"),
                prompt = o.getString("prompt"),
            )
        }
    } catch (_: Exception) {
        emptyList()
    }

    private companion object {
        const val KEY = "custom_commands"  // v1 — keep
    }
}
