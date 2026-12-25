package io.configbridge

import org.json.JSONArray
import org.json.JSONObject

/** One edit made on the web page. [value] is null when [op] is "remove". */
data class Change(val path: String, val op: String, val value: Any?)

private val FORBIDDEN = setOf("__proto__", "constructor", "prototype")

private fun segments(path: String): List<String> {
    require(path.startsWith("/")) { "Invalid setting path: $path" }
    return path.substring(1).split('/').map { it.replace("~1", "/").replace("~0", "~") }
        .also { parts -> require(parts.none { it in FORBIDDEN }) { "Forbidden setting path: $path" } }
}

/** Every path your form lets the page change: field paths and group toggles. */
fun formPaths(form: JSONObject): Set<String> = buildSet {
    val sections = form.getJSONArray("sections")
    for (s in 0 until sections.length()) {
        val groups = sections.getJSONObject(s).getJSONArray("groups")
        for (g in 0 until groups.length()) {
            val group = groups.getJSONObject(g)
            if (group.has("toggle")) add(group.getString("toggle"))
            val fields = group.getJSONArray("fields")
            for (f in 0 until fields.length()) add(fields.getJSONObject(f).getString("path"))
        }
    }
}

/**
 * [changes] without any to a setting your form marked `readOnly`. A server older than guided setup
 * shows those as editable, so pass changes through this before [applyChanges].
 */
fun withoutReadOnly(changes: List<Change>, form: JSONObject): List<Change> {
    val fixed = buildSet {
        val sections = form.getJSONArray("sections")
        for (s in 0 until sections.length()) {
            val groups = sections.getJSONObject(s).getJSONArray("groups")
            for (g in 0 until groups.length()) {
                val fields = groups.getJSONObject(g).getJSONArray("fields")
                for (f in 0 until fields.length()) {
                    val field = fields.getJSONObject(f)
                    if (field.optBoolean("readOnly")) add(field.getString("path"))
                }
            }
        }
    }
    return changes.filterNot { it.path in fixed }
}

/**
 * Returns a copy of [settings] with the edits applied. Throws, changing nothing, if an edit
 * names a path that was not in your form. Check each value's type before you use it.
 *
 * [changes] holds only what the user altered, so [settings] must already have everything else,
 * including values you pre-filled in the form but have not stored.
 */
fun applyChanges(settings: JSONObject, changes: List<Change>, allowedPaths: Set<String>): JSONObject {
    val copy = JSONObject(settings.toString())
    for (change in changes) {
        require(change.path in allowedPaths) { "The page changed a setting that was not in the form: ${change.path}" }
        require(change.op == "set" || change.op == "remove") { "Unknown change: ${change.op}" }
        val parts = segments(change.path)
        var node: Any = copy
        for (part in parts.dropLast(1)) {
            node = when (val current = node) {
                is JSONObject -> {
                    if (!current.has(part) || current.isNull(part)) current.put(part, JSONObject())
                    current.get(part)
                }
                is JSONArray -> current.get(part.toInt())
                else -> throw IllegalArgumentException("Setting path goes through a value: ${change.path}")
            }
        }
        val last = parts.last()
        when (node) {
            is JSONObject -> if (change.op == "remove") node.remove(last) else node.put(last, change.value)
            is JSONArray -> {
                val index = last.toInt()
                require(index in 0 until node.length()) { "No such list entry: ${change.path}" }
                if (change.op == "remove") node.remove(index) else node.put(index, change.value)
            }
            else -> throw IllegalArgumentException("Setting path goes through a value: ${change.path}")
        }
    }
    return copy
}

internal fun parseChanges(plaintext: String): List<Change> {
    val json = JSONObject(plaintext)
    require(json.getInt("configbridge") == 1) { "Unsupported result version" }
    return changesIn(json)
}

internal fun changesIn(json: JSONObject): List<Change> {
    val changes = json.getJSONArray("changes")
    return List(changes.length()) {
        val change = changes.getJSONObject(it)
        val op = change.getString("op")
        Change(change.getString("path"), op, if (op == "set") change.get("value") else null)
    }
}
