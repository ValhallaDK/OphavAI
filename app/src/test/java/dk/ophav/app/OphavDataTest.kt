package dk.ophav.app

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class OphavDataTest {
    private val father = Person("Søren Jensen", "12 MAR 1840", "Sæby", "", id = "father")
    private val mother = Person("Maren Pedersdatter", "", "", "", id = "mother")
    private val child = Person("Anna Sørensen", "1868", "Østervrå", "Line one\nLine two",
        id = "child", father = father.id, mother = mother.id, died = "1930",
        occupation = "Syerske", deathPlace = "Hjørring")
    private val source = ResearchSource(id = "s1", title = "Kirkebog", personId = child.id,
        archive = "Rigsarkivet", reference = "Opslag 42", url = "https://example.invalid",
        notes = "Original stavning", status = "Dokumenteret fund")
    private val task = ResearchTask(id = "t1", personId = child.id, question = "Find dåb",
        plan = "Undersøg sogn", result = "Intet fund i 1867", status = "I gang", priority = "Høj")
    private val backup = OphavBackup(listOf(father, mother, child), listOf(source), listOf(task))

    @Test fun backupRoundTripPreservesAllDataAndIds() {
        assertEquals(backup, OphavBackup.decode(backup.encode()))
        assertEquals(backup.people, readPeople(writePeople(backup.people)))
        assertEquals(backup.sources, readSources(writeSources(backup.sources)))
        assertEquals(backup.tasks, readTasks(writeTasks(backup.tasks)))
    }

    @Test fun emptyArchiveRoundTrip() {
        val empty = OphavBackup(emptyList(), emptyList(), emptyList())
        assertEquals(empty, OphavBackup.decode(empty.encode()))
    }

    @Test fun rejectsDanglingPersonAndDuplicateIds() {
        assertThrows(IllegalArgumentException::class.java) {
            backup.copy(sources = listOf(source.copy(personId = "missing"))).encode()
        }
        assertThrows(IllegalArgumentException::class.java) {
            backup.copy(tasks = listOf(task, task)).encode()
        }
        assertThrows(IllegalArgumentException::class.java) {
            backup.copy(people = listOf(child, mother)).encode()
        }
    }

    @Test fun rejectsCyclicFamilies() {
        assertThrows(IllegalArgumentException::class.java) {
            backup.copy(people = listOf(father.copy(father = child.id), mother, child)).encode()
        }
        assertTrue(hasAncestor(father.id, child.id,
            listOf(father.copy(father = child.id), child, mother)))
        assertFalse(hasAncestor(child.id, "absent", backup.people))
    }

    @Test fun rejectsUnknownBackupVersionAndInvalidTaskStatus() {
        val json = JSONObject(backup.encode()).put("version", 999)
        assertThrows(IllegalArgumentException::class.java) { OphavBackup.decode(json.toString()) }
        assertThrows(IllegalArgumentException::class.java) {
            backup.copy(tasks = listOf(task.copy(status = "Ukendt"))).encode()
        }
    }

    @Test fun taskSuggestionsAreLinkedAndDoNotInventFacts() {
        val suggestions = suggestedTasks(mother)
        assertTrue(suggestions.any { it.question == "Find fødsel og dåb" })
        assertTrue(suggestions.any { it.question == "Undersøg forældre" })
        assertTrue(suggestions.all { it.personId == mother.id && it.result.isEmpty() })
        assertFalse(suggestedTasks(child).any { it.question == "Undersøg forældre" })
        assertFalse(suggestedTasks(child).any { it.question == "Find fødsel og dåb" })
    }

    @Test fun taskPriorityAndBrief() {
        val low = task.copy(id = "t2", priority = "Lav")
        val closed = task.copy(id = "t3", status = "Afsluttet")
        assertEquals(listOf(task, low, closed), sortedTasks(listOf(closed, low, task)))
        val brief = researchBrief(task, child)
        assertTrue(brief.contains("Anna Sørensen"))
        assertTrue(brief.contains("Intet fund i 1867"))
        assertTrue(brief.contains("ikke nødvendigvis dokumenterede"))
        assertFalse(brief.contains(child.notes))
    }

    @Test fun gedcomRoundTripPreservesParentLinksAndVitalEvents() {
        val result = Gedcom.decode(Gedcom.encode(backup.people))
        val restored = result.first { it.name == child.name }
        assertEquals(father.name, result.first { it.id == restored.father }.name)
        assertEquals(mother.name, result.first { it.id == restored.mother }.name)
        assertEquals(child.deathPlace, restored.deathPlace)
        assertEquals(child.died, restored.died)
        assertEquals(child.occupation, restored.occupation)
    }
}
