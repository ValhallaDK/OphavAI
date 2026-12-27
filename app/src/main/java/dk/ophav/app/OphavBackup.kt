package dk.ophav.app

import org.json.JSONArray
import org.json.JSONObject

data class OphavBackup(
    val people: List<Person>,
    val sources: List<ResearchSource>,
    val tasks: List<ResearchTask>
) {
    fun encode(): String {
        validate()
        return JSONObject().put("format", FORMAT).put("version", VERSION)
            .put("people", encodePeople(people))
            .put("sources", JSONArray(writeSources(sources)))
            .put("tasks", encodeTasks(tasks)).toString(2)
    }

    fun validate() {
        fun requireIds(ids: List<String>) {
            require(ids.none { it.isBlank() } && ids.toSet().size == ids.size) {
                "Sikkerhedskopien indeholder manglende eller dublerede ID'er"
            }
        }
        requireIds(people.map { it.id })
        requireIds(sources.map { it.id })
        requireIds(tasks.map { it.id })
        val ids = people.map { it.id }.toSet()
        require(people.all { it.name.isNotBlank() }) { "En person mangler navn" }
        fun validPerson(id: String) = id.isBlank() || id in ids
        for (p in people) {
            require(validPerson(p.father) && validPerson(p.mother) &&
                (p.father.isBlank() || p.father != p.mother)) { "Ugyldig forældrerelation" }
        }
        // Topological traversal: detects cycles without recursive calls or one search per person.
        val parentCount = people.associate { p ->
            p.id to listOf(p.father, p.mother).count { it.isNotBlank() }
        }.toMutableMap()
        val children = mutableMapOf<String, MutableList<String>>()
        people.forEach { p ->
            listOf(p.father, p.mother).filter { it.isNotBlank() }.forEach { parent ->
                children.getOrPut(parent) { mutableListOf() }.add(p.id)
            }
        }
        val queue = java.util.ArrayDeque(parentCount.filterValues { it == 0 }.keys)
        var visited = 0
        while (queue.isNotEmpty()) {
            val parent = queue.removeFirst()
            visited++
            children[parent].orEmpty().forEach { child ->
                val remaining = parentCount.getValue(child) - 1
                parentCount[child] = remaining
                if (remaining == 0) queue.add(child)
            }
        }
        require(visited == people.size) { "Cirkulær familierelation" }
        require(sources.all { it.title.isNotBlank() && validPerson(it.personId) }) {
            "En kilde mangler titel eller har en ugyldig personhenvisning"
        }
        require(tasks.all { it.question.isNotBlank() && validPerson(it.personId) &&
            it.status in taskStatuses && it.priority in taskPriorities }) {
            "En forskningsopgave er ugyldig"
        }
    }

    companion object {
        const val FORMAT = "ophav-backup"
        const val VERSION = 1
        const val MAX_BYTES = 10 * 1024 * 1024

        fun decode(raw: String): OphavBackup {
            val json = JSONObject(raw.removePrefix("\uFEFF"))
            require(json.getString("format") == FORMAT && json.getInt("version") == VERSION) {
                "Filformat eller version understøttes ikke"
            }
            return OphavBackup(
                decodePeople(json.getJSONArray("people")),
                decodeSources(json.getJSONArray("sources")),
                decodeTasks(json.getJSONArray("tasks"))
            ).also { it.validate() }
        }
    }
}
