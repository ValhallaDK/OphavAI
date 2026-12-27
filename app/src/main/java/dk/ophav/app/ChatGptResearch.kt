package dk.ophav.app

/** Produces a research request for the user's own ChatGPT session. No network request is made. */
fun chatGptResearchPrompt(question: String, context: String, deepSearch: Boolean): String {
    require(question.isNotBlank() && question.length <= 700 && context.length <= 4000)
    return buildString {
        appendLine("OPHAV – dansk slægtsforskning")
        appendLine("Du er min specialiserede danske slægtsforskningsassistent. Svar på dansk.")
        if (deepSearch) {
            appendLine("Undersøg grundigt med de offentlige web- og arkivværktøjer, du faktisk har adgang til.")
            appendLine(DeepResearch.RULES)
            appendLine(DeepResearch.DISCOVERY)
            appendLine(DeepResearch.FOLLOW_UP)
            appendLine("Gennemfør begge søgerunder, inden du skriver den samlede rapport. Følg op selv, også hvis første runde er resultatløs.")
            appendLine(DeepResearch.SYNTHESIS)
        } else {
            appendLine("Lav en prioriteret forskningsplan uden at foretage eller påstå arkivsøgninger.")
        }
        appendLine("Skeln mellem dokumenterede fund, hypoteser og ubekræftede spor. Angiv præcise kildehenvisninger, datoer, opslag, links og hvad du rent faktisk har kontrolleret. Opfind aldrig kilder. Fortæl om utilgængelige arkiver og foreslå næste skridt. Beskyt levende personers private oplysninger.")
        appendLine()
        appendLine("FORSKNINGSSPØRGSMÅL")
        appendLine(question.trim())
        if (context.isNotBlank()) {
            appendLine()
            appendLine("OPLYSNINGER FRA OPHAV (kan være ubekræftede)")
            appendLine(context.trim())
        }
    }.trim()
}

fun chatGptResearchNotes(answer: String): String {
    require(answer.isNotBlank() && answer.length <= 30000)
    return "ChatGPT-svar · manuelt indsat\nKilder og påstande er ikke verificeret af Ophav.\n\n" + answer.trim()
}
