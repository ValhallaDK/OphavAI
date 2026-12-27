package dk.ophav.app

import org.json.JSONObject
import java.net.URI
import javax.net.ssl.HttpsURLConnection

data class AiCitation(val title: String, val url: String, val start: Int, val end: Int)
data class AiResearchResult(
    val answer: String,
    val mode: String,
    val citations: List<AiCitation>,
    val webCalls: Int,
    val model: String,
    val incomplete: Boolean,
    val inputTokens: Int,
    val outputTokens: Int
)

data class AiResearchRequest(val question: String, val context: String, val mode: String) {
    fun json(): String {
        require(question.isNotBlank() && question.length <= 700)
        require(context.length <= 4000)
        require(mode in listOf("plan", "web"))
        return JSONObject().put("question", question.trim())
            .put("context", context.trim()).put("mode", mode).toString()
    }
}

/** No private notes, attached sources or other relatives are added automatically. */
fun aiPersonContext(person: Person?): String = if (person == null) "" else buildString {
    appendLine("Registrerede oplysninger (kan være ubekræftede):")
    appendLine("Navn: ${person.name}")
    if (person.born.isNotBlank()) appendLine("Født: ${person.born}")
    if (person.place.isNotBlank()) appendLine("Fødested: ${person.place}")
    if (person.died.isNotBlank()) appendLine("Død: ${person.died}")
    if (person.deathPlace.isNotBlank()) appendLine("Dødssted: ${person.deathPlace}")
    if (person.occupation.isNotBlank()) appendLine("Erhverv: ${person.occupation}")
}.trim().take(4000)

object AiResearchClient {
    private val archiveDomains = listOf("rigsarkivet.dk", "link-lives.dk", "kb.dk", "statsbiblioteket.dk",
        "arkiv.dk", "danishfamilysearch.dk", "slaegt.dk", "digdag.dk")

    fun endpoint(base: String): URI {
        val uri = URI(base.trim())
        require(uri.scheme.equals("https", ignoreCase = true) && uri.host != null &&
            uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null &&
            (uri.rawPath.isNullOrEmpty() || uri.rawPath == "/")) {
            "Angiv serverens HTTPS-adresse uden sti, kode eller parametre"
        }
        return URI("https", null, uri.host, uri.port, "/v1/research", null, null)
    }

    private fun allowedCitation(raw: String): Boolean = runCatching {
        val uri = URI(raw)
        val host = uri.host?.lowercase() ?: return@runCatching false
        uri.scheme == "https" && uri.rawUserInfo == null && uri.port == -1 &&
            archiveDomains.any { host == it || host.endsWith(".$it") }
    }.getOrDefault(false)

    fun parseResponse(raw: String): AiResearchResult {
        val obj = JSONObject(raw)
        val answer = obj.getString("answer")
        require(answer.isNotBlank() && answer.length <= 50000)
        val mode = obj.getString("mode")
        require(mode in listOf("plan", "web"))
        val calls = obj.getInt("webCalls")
        require(calls >= 0)
        val array = obj.getJSONArray("citations")
        val citations = if (mode == "web" && calls > 0) buildList {
            repeat(array.length().coerceAtMost(30)) { i ->
                val a = array.getJSONObject(i)
                val url = a.getString("url")
                val start = a.getInt("start")
                val end = a.getInt("end")
                if (allowedCitation(url) && start >= 0 && end > start && end <= answer.length) {
                    add(AiCitation(a.optString("title").ifBlank { url }, url, start, end))
                }
            }
        } else emptyList()
        return AiResearchResult(answer, mode, citations, calls, obj.optString("model"),
            obj.optBoolean("incomplete"), obj.optInt("inputTokens").coerceAtLeast(0),
            obj.optInt("outputTokens").coerceAtLeast(0))
    }

    fun research(base: String, token: String, request: AiResearchRequest): AiResearchResult {
        require(token.length >= 32 && token.none { it.isWhitespace() }) { "Angiv serverens beta-adgangskode" }
        val url = endpoint(base).toURL()
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15000
            connection.readTimeout = 100000
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            val body = request.json().toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            if (status != 200) throw IllegalStateException(when(status) {
                401 -> "Adgangskoden er forkert."
                403 -> "Websøgning er ikke aktiveret på denne server."
                429 -> "Serverens grænse er nået, eller en opgave er allerede i gang."
                504 -> "Serveren nåede tidsgrænsen."
                else -> "Serveren kunne ikke gennemføre opgaven (HTTP $status)."
            })
            val raw = connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    require(out.size() + read <= 512 * 1024) { "AI-svaret er for stort" }
                    out.write(buffer, 0, read)
                }
                out.toString("UTF-8")
            }
            return parseResponse(raw).also { require(it.mode == request.mode) }
        } finally {
            connection.disconnect()
        }
    }
}

fun researchResultNotes(result: AiResearchResult): String = buildString {
    appendLine(if (result.mode == "web") "AI-undersøgelse · ${result.webCalls} afsluttede websøgninger" else "AI-forskningsplan · ingen arkivsøgning udført")
    if (result.incomplete) appendLine("Svar afbrudt af serverens budgetgrænse.")
    appendLine("AI-tekst, ikke et verificeret stamtræsfund.")
    appendLine(result.answer)
    if (result.citations.isNotEmpty()) {
        appendLine("\nKildehenvisninger (skal kontrolleres):")
        result.citations.distinctBy { it.url }.forEach { appendLine("${it.title}: ${it.url}") }
    }
}
