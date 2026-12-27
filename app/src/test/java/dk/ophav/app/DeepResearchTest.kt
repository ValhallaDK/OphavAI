package dk.ophav.app

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DeepResearchTest {
    @Test fun deepResearchFollowsNewLeadsEvenAfterAnEmptySearch() = runBlocking {
        val calls = mutableListOf<Boolean>()
        val source = WebResearchSource("Fiktiv historisk adressebog", "https://example.org/adressebog")
        val report = DeepResearch.run("Aksel Eksempel Varde", "", ResearchDepth.DEEP) { instructions, input, web ->
            val request = JSONObject(input)
            assertEquals("Aksel Eksempel Varde", request.getString("forskningsspørgsmål"))
            calls.add(web)
            when (calls.size) {
                1 -> {
                    assertTrue(instructions.contains("SEPARATE"))
                    assertTrue(instructions.contains("uden sted"))
                    ResearchPass("Ingen fund; prøv omvendt navnerækkefølge", 2, emptyList())
                }
                2 -> {
                    assertTrue(instructions.contains("Hvis runde 1 fandt intet"))
                    assertTrue(input.contains("Ingen fund"))
                    ResearchPass("Fiktivt spor med initial og andet sted", 3, listOf(source))
                }
                else -> {
                    assertTrue(input.contains("Fiktivt spor"))
                    assertTrue(input.contains(source.url))
                    ResearchPass("Samlet svar", 0, emptyList())
                }
            }
        }
        assertEquals(listOf(true, true, false), calls)
        assertEquals(5, report.webCalls)
        assertEquals(2, report.roundsWithSearch)
        assertEquals(listOf(source), report.sources)
        assertTrue(report.notes("test").contains(source.url))
    }
    @Test fun noWebCallsNeverMisrepresentedAsActualResearch() = runBlocking {
        val calls = mutableListOf<Boolean>()
        val report = DeepResearch.run("Historisk person", "", ResearchDepth.DEEP) { instructions, _, web ->
            calls.add(web)
            if (calls.size == 3) assertTrue(instructions.contains("EKSTRA SPORJAGT"))
            ResearchPass("Jeg har fundet noget", 0, listOf(WebResearchSource("Påstået kilde", "https://example.org/")))
        }
        assertEquals(listOf(true, true, true, false), calls)
        assertEquals(3, report.searchRounds)
        assertEquals(0, report.webCalls)
        assertTrue(report.coverage.contains("Ingen afsluttede"))
        assertTrue(report.sources.isEmpty())
    }
    @Test fun finishedSearchesCanBeRetainedAsExplicitlyPartialReport() {
        val source = WebResearchSource("Historisk kilde", "https://example.org/historie")
        val partial = DeepResearch.partialReport(ResearchDepth.DEEP, listOf(ResearchPass("Færdig runde", 2, listOf(source))))!!
        assertTrue(partial.partial)
        assertTrue(partial.coverage.contains("Delresultat"))
        assertTrue(partial.answer.contains("Færdig runde"))
        assertEquals(listOf(source), partial.sources)
        assertNull(DeepResearch.partialReport(ResearchDepth.DEEP, emptyList()))
    }
    @Test fun quickAndPlanUseOneRequestOnly() = runBlocking {
        for (depth in listOf(ResearchDepth.PLAN, ResearchDepth.QUICK)) {
            var calls = 0
            val report = DeepResearch.run("Historisk person", "", depth) { _, _, web ->
                calls++
                assertEquals(depth == ResearchDepth.QUICK, web)
                ResearchPass("Svar", if (web) 1 else 0, emptyList())
            }
            assertEquals(1, calls)
            assertEquals(if (depth == ResearchDepth.QUICK) 1 else 0, report.webCalls)
        }
    }
}
