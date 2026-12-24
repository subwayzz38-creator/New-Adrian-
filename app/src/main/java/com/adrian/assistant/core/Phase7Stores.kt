package com.adrian.assistant.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** User-controlled memory. Nothing is retained until the user enables memory and saves an item. */
class AdrianMemoryStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("adrian_memory", Context.MODE_PRIVATE)
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(value) { prefs.edit().putBoolean("enabled", value).apply() }

    fun all(): List<String> = runCatching {
        val encrypted = prefs.getString("items", "") ?: ""
        if (encrypted.isBlank()) return@runCatching emptyList()
        val a = JSONArray(AdrianSecretVault.decrypt(encrypted))
        (0 until a.length()).mapNotNull { a.optString(it).takeIf { value -> value.isNotBlank() } }
    }.getOrDefault(emptyList())

    fun remember(value: String): Boolean {
        if (!enabled || value.isBlank()) return false
        val items = (all() + value.trim()).distinct().takeLast(100)
        prefs.edit().putString("items", AdrianSecretVault.encrypt(JSONArray(items).toString())).apply()
        return true
    }

    fun delete(value: String) { prefs.edit().putString("items", AdrianSecretVault.encrypt(JSONArray(all().filterNot { it == value }).toString())).apply() }
    fun clear() { prefs.edit().remove("items").apply() }

    companion object {
        @Volatile private var instance: AdrianMemoryStore? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: AdrianMemoryStore(context).also { instance = it }
        }
    }
}


/** Explicitly user-provided assistant profile. Stored locally; shared with cloud AI only when enabled. */
class AdrianProfileStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("adrian_profile", Context.MODE_PRIVATE)
    var displayName: String
        get() = prefs.getString("display_name", "").orEmpty()
        set(value) { prefs.edit().putString("display_name", value.trim().take(60)).apply() }
    var responseStyle: String
        get() = prefs.getString("response_style", "balanced") ?: "balanced"
        set(value) { prefs.edit().putString("response_style", value).apply() }
    /** "gemini" (built-in Firebase AI Logic), "custom" (OpenAI-compatible), or "offline" (local only). */
    var aiEngineMode: String
        get() = prefs.getString("ai_engine_mode", "gemini") ?: "gemini"
        set(value) { prefs.edit().putString("ai_engine_mode", value).apply() }
    var shareContext: Boolean
        get() = prefs.getBoolean("share_context", true)
        set(value) { prefs.edit().putBoolean("share_context", value).apply() }
    var speakReplies: Boolean
        get() = prefs.getBoolean("speak_replies", true)
        set(value) { prefs.edit().putBoolean("speak_replies", value).apply() }

    fun clear() { prefs.edit().clear().apply() }

    companion object {
        @Volatile private var instance: AdrianProfileStore? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: AdrianProfileStore(context).also { instance = it }
        }
    }
}

data class AdrianTask(val id: Long, val title: String, val done: Boolean = false, val project: String = "Inbox")
data class AdrianNote(val id: Long, val title: String, val body: String, val project: String = "Inbox")

/**
 * Local personal workspace (Release 7.5): projects, tasks grouped by project, and notes.
 * Everything stays on this device. Use export/import to back up or move it; there is no cloud sync.
 */
class AdrianWorkspaceStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("adrian_workspace", Context.MODE_PRIVATE)
    private var counter = 0L
    private fun newId(): Long = System.currentTimeMillis() * 1000 + (counter++ % 1000)

    fun tasks(): List<AdrianTask> = runCatching {
        val a = JSONArray(prefs.getString("tasks", "[]") ?: "[]")
        (0 until a.length()).map { i -> a.getJSONObject(i).let { AdrianTask(it.optLong("id"), it.optString("title"), it.optBoolean("done"), it.optString("project", "Inbox").ifBlank { "Inbox" }) } }
    }.getOrDefault(emptyList())

    fun notes(): List<AdrianNote> = runCatching {
        val a = JSONArray(prefs.getString("notes", "[]") ?: "[]")
        (0 until a.length()).map { i -> a.getJSONObject(i).let { AdrianNote(it.optLong("id"), it.optString("title"), it.optString("body"), it.optString("project", "Inbox").ifBlank { "Inbox" }) } }
    }.getOrDefault(emptyList())

    fun projects(): List<String> {
        val stored = runCatching {
            val a = JSONArray(prefs.getString("projects", "[]") ?: "[]")
            (0 until a.length()).map { a.optString(it) }
        }.getOrDefault(emptyList())
        return (listOf("Inbox") + stored + tasks().map { it.project } + notes().map { it.project }).filter { it.isNotBlank() }.distinct()
    }

    fun add(title: String, project: String = "Inbox") {
        if (title.isBlank()) return
        saveTasks((tasks() + AdrianTask(newId(), title.trim(), false, project.ifBlank { "Inbox" })).takeLast(500))
    }
    fun toggle(id: Long) = saveTasks(tasks().map { if (it.id == id) it.copy(done = !it.done) else it })
    fun remove(id: Long) = saveTasks(tasks().filterNot { it.id == id })
    fun moveTask(id: Long, project: String) = saveTasks(tasks().map { if (it.id == id) it.copy(project = project) else it })

    fun addNote(title: String, body: String, project: String = "Inbox") {
        if (title.isBlank() && body.isBlank()) return
        saveNotes((notes() + AdrianNote(newId(), title.trim().ifBlank { body.trim().take(40) }, body.trim(), project.ifBlank { "Inbox" })).takeLast(300))
    }
    fun removeNote(id: Long) = saveNotes(notes().filterNot { it.id == id })

    fun addProject(name: String) {
        val n = name.trim()
        if (n.isBlank() || projects().any { it.equals(n, true) }) return
        val stored = projects().filter { it != "Inbox" } + n
        prefs.edit().putString("projects", JSONArray(stored).toString()).apply()
    }
    /** Deleting a project moves its tasks and notes to Inbox; nothing is lost. */
    fun deleteProject(name: String) {
        if (name == "Inbox") return
        saveTasks(tasks().map { if (it.project == name) it.copy(project = "Inbox") else it })
        saveNotes(notes().map { if (it.project == name) it.copy(project = "Inbox") else it })
        prefs.edit().putString("projects", JSONArray(projects().filter { it != "Inbox" && it != name }).toString()).apply()
    }

    fun clearAll() { prefs.edit().remove("tasks").remove("notes").remove("projects").apply() }

    // ── export / import (Release 7.5) ──
    fun exportJson(): String {
        val t = JSONArray(); tasks().forEach { t.put(JSONObject().put("id", it.id).put("title", it.title).put("done", it.done).put("project", it.project)) }
        val n = JSONArray(); notes().forEach { n.put(JSONObject().put("id", it.id).put("title", it.title).put("body", it.body).put("project", it.project)) }
        return JSONObject().put("app", "ADRIAN").put("kind", "workspace").put("version", 1).put("exportedAt", System.currentTimeMillis())
            .put("projects", JSONArray(projects())).put("tasks", t).put("notes", n).toString(2)
    }

    /** Returns a human summary. Throws IllegalArgumentException for files that aren't an ADRIAN workspace export. */
    fun importJson(json: String, replace: Boolean): String {
        val o = runCatching { JSONObject(json) }.getOrElse { throw IllegalArgumentException("That file isn't valid JSON.") }
        require(o.optString("app") == "ADRIAN" && o.optString("kind") == "workspace") { "That isn't an ADRIAN workspace export." }
        val ta = o.optJSONArray("tasks") ?: JSONArray()
        val na = o.optJSONArray("notes") ?: JSONArray()
        val pa = o.optJSONArray("projects") ?: JSONArray()
        val inTasks = (0 until ta.length()).map { ta.getJSONObject(it).let { x -> AdrianTask(x.optLong("id"), x.optString("title"), x.optBoolean("done"), x.optString("project", "Inbox").ifBlank { "Inbox" }) } }
        val inNotes = (0 until na.length()).map { na.getJSONObject(it).let { x -> AdrianNote(x.optLong("id"), x.optString("title"), x.optString("body"), x.optString("project", "Inbox").ifBlank { "Inbox" }) } }
        val inProjects = (0 until pa.length()).map { pa.optString(it) }.filter { it.isNotBlank() && it != "Inbox" }
        val baseTasks = if (replace) emptyList() else tasks()
        val baseNotes = if (replace) emptyList() else notes()
        val baseProjects = if (replace) emptyList() else projects().filter { it != "Inbox" }
        saveTasks((baseTasks + inTasks.filter { n -> baseTasks.none { it.id == n.id } }).takeLast(500))
        saveNotes((baseNotes + inNotes.filter { n -> baseNotes.none { it.id == n.id } }).takeLast(300))
        prefs.edit().putString("projects", JSONArray((baseProjects + inProjects).distinct()).toString()).apply()
        return "Imported ${inTasks.size} tasks, ${inNotes.size} notes and ${inProjects.size} projects" + if (replace) " (replaced existing data)." else " (merged)."
    }

    private fun saveTasks(items: List<AdrianTask>) {
        val a = JSONArray(); items.forEach { a.put(JSONObject().put("id", it.id).put("title", it.title).put("done", it.done).put("project", it.project)) }
        prefs.edit().putString("tasks", a.toString()).apply()
    }
    private fun saveNotes(items: List<AdrianNote>) {
        val a = JSONArray(); items.forEach { a.put(JSONObject().put("id", it.id).put("title", it.title).put("body", it.body).put("project", it.project)) }
        prefs.edit().putString("notes", a.toString()).apply()
    }

    companion object {
        @Volatile private var instance: AdrianWorkspaceStore? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: AdrianWorkspaceStore(context).also { instance = it }
        }
    }
}

data class AdrianRoutine(val name: String, val commands: List<String>)

/** Starter routines are explicit user-triggered command sequences; never run on their own. */
class AdrianRoutineStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("adrian_routines", Context.MODE_PRIVATE)
    fun all(): List<AdrianRoutine> = runCatching {
        val a = JSONArray(prefs.getString("items", "[]") ?: "[]")
        (0 until a.length()).map { i -> a.getJSONObject(i).let { o ->
            val c = o.optJSONArray("commands") ?: JSONArray()
            AdrianRoutine(o.optString("name"), (0 until c.length()).map { c.optString(it) })
        } }
    }.getOrDefault(emptyList())
    fun save(routine: AdrianRoutine) {
        val updated = (all().filterNot { it.name.equals(routine.name, true) } + routine).takeLast(30)
        val a = JSONArray(); updated.forEach { r -> a.put(JSONObject().put("name", r.name).put("commands", JSONArray(r.commands))) }
        prefs.edit().putString("items", a.toString()).apply()
    }
    fun delete(name: String) {
        val a = JSONArray(); all().filterNot { it.name == name }.forEach { r -> a.put(JSONObject().put("name", r.name).put("commands", JSONArray(r.commands))) }
        prefs.edit().putString("items", a.toString()).apply()
    }
    companion object {
        @Volatile private var instance: AdrianRoutineStore? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: AdrianRoutineStore(context).also { instance = it }
        }
    }
}
