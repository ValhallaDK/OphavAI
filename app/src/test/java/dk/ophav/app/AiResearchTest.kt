package dk.ophav.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AiResearchTest {
    @Test fun endpointRequiresHttpsAndNoExtraFields() {
        assertEquals("https://example.org/v1/research", AiResearchClient.endpoint("https://example.org/").toString())
        listOf("http://example.org", "https://u:p@example.org", "https://example.org/?x=1",
            "https://example.org/research", "https://example.org/#x").forEach { url ->
            assertThrows(IllegalArgumentException::class.java) { AiResearchClient.endpoint(url) }
        }
    }

    @Test fun onlyExplicitQuestionAndContextAreSerialized() {
        val request = AiResearchRequest(" Find dåb ", " Historisk sogn ", "plan")
        val json = JSONObject(request.json())
        assertEquals(setOf("question", "context", "mode"), json.keys().asSequence().toSet())
        assertEquals("Find dåb", json.getString("question"))
        assertThrows(IllegalArgumentException::class.java) {
            AiResearchRequest("a".repeat(701), "", "plan").json()
        }
        val p = Person("Fiktiv", "1830", "Sæby", "PRIVATE NOTE", id = "person", father = "parent")
        assertTrue(aiPersonContext(p).contains("Fiktiv"))
        assertFalse(aiPersonContext(p).contains("PRIVATE NOTE"))
        assertFalse(aiPersonContext(p).contains("parent"))
    }

    @Test fun parsedCitationsAreHttpsArchiveOnlyAndRangeChecked() {
        val arr = JSONArray()
            .put(JSONObject().put("title", "Rigsarkivet").put("url", "https://soeg.rigsarkivet.dk/")
                .put("start", 0).put("end", 4))
            .put(JSONObject().put("title", "Falsk").put("url", "https://rigsarkivet.dk.evil.example/")
                .put("start", 0).put("end", 4))
            .put(JSONObject().put("title", "Udenfor").put("url", "https://rigsarkivet.dk/")
                .put("start", 0).put("end", 200))
        val json = JSONObject().put("answer", "Test svar").put("mode","web").put("webCalls",1)
            .put("citations",arr).put("model","test")
        val result = AiResearchClient.parseResponse(json.toString())
        assertEquals(1, result.citations.size)
        assertTrue(researchResultNotes(result).contains("https://soeg.rigsarkivet.dk/"))
        assertTrue(researchResultNotes(result).contains("ikke et verificeret stamtræsfund"))
        json.put("webCalls", 0)
        assertEquals(0, AiResearchClient.parseResponse(json.toString()).citations.size)
    }
}
