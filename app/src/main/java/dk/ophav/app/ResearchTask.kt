package dk.ophav.app

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

val taskStatuses = listOf("Åben", "I gang", "Afsluttet")
val taskPriorities = listOf("Høj", "Normal", "Lav")

data class ResearchTask(
    val id: String = UUID.randomUUID().toString(),
    val personId: String = "",
    val question: String = "",
    val plan: String = "",
    val result: String = "",
    val status: String = "Åben",
    val priority: String = "Normal"
)

internal fun decodeTasks(array: JSONArray): List<ResearchTask> = List(array.length()) { i ->
    val o = array.getJSONObject(i)
    ResearchTask(
        id = o.getString("id"),
        personId = o.optString("personId"),
        question = o.getString("question"),
        plan = o.optString("plan"),
        result = o.optString("result"),
        status = o.optString("status", "Åben"),
        priority = o.optString("priority", "Normal")
    )
}

internal fun encodeTasks(tasks: List<ResearchTask>): JSONArray = JSONArray().apply {
    tasks.forEach { t ->
        put(JSONObject().put("id", t.id).put("personId", t.personId).put("question", t.question)
            .put("plan", t.plan).put("result", t.result).put("status", t.status).put("priority", t.priority))
    }
}

fun readTasks(raw: String): List<ResearchTask> = decodeTasks(JSONArray(raw))
fun writeTasks(tasks: List<ResearchTask>): String = encodeTasks(tasks).toString()

fun sortedTasks(tasks: List<ResearchTask>): List<ResearchTask> =
    tasks.sortedWith(compareBy<ResearchTask> { it.status == "Afsluttet" }
        .thenBy { taskPriorities.indexOf(it.priority).let { rank -> if (rank < 0) 1 else rank } })

fun suggestedTasks(person: Person): List<ResearchTask> = buildList {
    fun suggest(question: String, plan: String) {
        add(ResearchTask(personId = person.id, question = question, plan = plan))
    }
    if (person.born.isBlank() || person.place.isBlank()) {
        suggest("Find fødsel og dåb", "Afgræns år og sogn; undersøg kirkebøger og folketællinger. Notér opslag og navnevarianter.")
    }
    if (person.father.isBlank() || person.mother.isBlank()) {
        suggest("Undersøg forældre", "Start med dåb eller fødsel og sammenhold med husstanden i folketællinger; registrér ikke en relation uden støtte.")
    }
    suggest("Undersøg bopæle og husstand", "Sammenlign folketællinger og adresser over tid. Notér alder, erhverv og øvrige husstandsmedlemmer.")
    if (person.died.isBlank() || person.deathPlace.isBlank()) {
        suggest("Undersøg dødsdato og dødssted", "Kun hvis personen formodes afdød: undersøg døds- og begravelsesregistre samt historiske bopæle.")
    }
}

/** Text only. The user must choose to copy this and decide where to use it. */
fun researchBrief(task: ResearchTask, person: Person?): String = buildString {
    appendLine("Slægtsforskningsopgave (Ophav)")
    appendLine("Mål: ${task.question}")
    if (person != null) {
        appendLine("Registrerede oplysninger (ikke nødvendigvis dokumenterede):")
        appendLine("Navn: ${person.name}")
        if (person.born.isNotBlank()) appendLine("Fødselsdato: ${person.born}")
        if (person.place.isNotBlank()) appendLine("Fødested: ${person.place}")
        if (person.died.isNotBlank()) appendLine("Dødsdato: ${person.died}")
        if (person.deathPlace.isNotBlank()) appendLine("Dødssted: ${person.deathPlace}")
        if (person.occupation.isNotBlank()) appendLine("Erhverv: ${person.occupation}")
    }
    if (task.plan.isNotBlank()) appendLine("Planlagte undersøgelser: ${task.plan}")
    if (task.result.isNotBlank()) appendLine("Hidtidige fund og noter: ${task.result}")
    appendLine("Lav en prioriteret forskningsplan. Skeln dokumenterede fund, hypoteser og negative søgninger. Angiv kilder og opslag, og opfind aldrig resultater eller adgang. Foreslå næste skridt på dansk.")
}
