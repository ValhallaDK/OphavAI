package dk.ophav.app

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Person(
    val name: String,
    val born: String,
    val place: String,
    val notes: String,
    val id: String = UUID.randomUUID().toString(),
    val father: String = "",
    val mother: String = "",
    val died: String = "",
    val occupation: String = "",
    val deathPlace: String = ""
)

fun readPeople(raw: String): List<Person> = decodePeople(JSONArray(raw), legacy = true)

internal fun decodePeople(array: JSONArray, legacy: Boolean = false): List<Person> =
    List(array.length()) { i ->
        val p = array.getJSONObject(i)
        Person(
            name = p.getString("name"),
            born = p.optString("born"),
            place = p.optString("place"),
            notes = p.optString("notes"),
            id = if (legacy) p.optString("id").ifBlank { UUID.randomUUID().toString() } else p.getString("id"),
            father = p.optString("father"),
            mother = p.optString("mother"),
            died = p.optString("died"),
            occupation = p.optString("occupation"),
            deathPlace = p.optString("deathPlace")
        )
    }

fun writePeople(people: List<Person>): String = encodePeople(people).toString()

internal fun encodePeople(people: List<Person>): JSONArray = JSONArray().apply {
    people.forEach { p ->
        put(JSONObject().put("name", p.name).put("born", p.born).put("place", p.place)
            .put("notes", p.notes).put("id", p.id).put("father", p.father).put("mother", p.mother)
            .put("died", p.died).put("occupation", p.occupation).put("deathPlace", p.deathPlace))
    }
}

fun hasAncestor(start: String, target: String?, people: List<Person>): Boolean {
    if (target == null || start.isBlank()) return false
    val byId = people.associateBy { it.id }
    val visited = mutableSetOf<String>()
    val queue = java.util.ArrayDeque<String>()
    queue.add(start)
    while (queue.isNotEmpty()) {
        val id = queue.removeFirst()
        if (id == target) return true
        if (!visited.add(id)) continue
        val p = byId[id] ?: continue
        listOf(p.father, p.mother).filter { it.isNotBlank() }.forEach { queue.add(it) }
    }
    return false
}
