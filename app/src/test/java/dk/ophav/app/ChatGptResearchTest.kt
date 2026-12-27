package dk.ophav.app

import org.junit.Assert.*
import org.junit.Test

class ChatGptResearchTest {
    @Test fun deepPromptIncludesReviewedFieldsAndResearchRules() {
        val prompt = chatGptResearchPrompt("Find dåben", "Sæby 1840", true)
        assertTrue(prompt.contains("Find dåben"))
        assertTrue(prompt.contains("Sæby 1840"))
        assertTrue(prompt.contains("faktisk har adgang til"))
        assertTrue(prompt.contains("Opfind aldrig kilder"))
    }
    @Test fun planningModeDoesNotClaimSearch() {
        val prompt = chatGptResearchPrompt("Find en plan", "", false)
        assertTrue(prompt.contains("uden at foretage eller påstå arkivsøgninger"))
        assertFalse(prompt.contains("OPLYSNINGER FRA OPHAV"))
    }
    @Test fun resultIsMarkedAsUnverified() {
        assertTrue(chatGptResearchNotes("  Et svar  ").endsWith("Et svar"))
        assertTrue(chatGptResearchNotes("Et svar").contains("ikke verificeret"))
    }
    @Test(expected = IllegalArgumentException::class)
    fun blankQuestionRejected() { chatGptResearchPrompt(" ", "", true) }
}
