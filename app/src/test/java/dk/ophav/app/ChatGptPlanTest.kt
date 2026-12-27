package dk.ophav.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.StringReader
import java.net.URI
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey

class ChatGptPlanTest {
    private val p = ChatGptPlanProtocol
    @Test fun officialAuthorizationAndPkce() {
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", p.challenge(verifier))
        val url = URI(p.authorizeUrl(p.DYNAMIC, "urn:uuid:fake", "http://127.0.0.1:1234/auth/callback", "unique-state", "unique-nonce", verifier, false))
        val q = p.query(url.rawQuery)
        assertEquals("auth.openai.com", url.host)
        assertEquals("Ophav", q["agent_name_hint"])
        assertEquals("S256", q["code_challenge_method"])
        assertEquals("unique-state", q["state"])
        assertTrue(q.getValue("scope").split(' ').contains(p.DIRECT))
        assertEquals("https://api.openai.com/v1", q["resource"])
    }
    @Test fun reauthorizationUsesIssuedClientWithoutNewAgent() {
        val url = URI(p.authorizeUrl("oaiapp_test", "urn:uuid:fake", "http://127.0.0.1:4321/auth/callback", "s", "n", "v", true))
        val q = p.query(url.rawQuery)
        assertEquals("oaiapp_test", q["client_id"])
        assertEquals("consent", q["prompt"])
        assertFalse(q.containsKey("agent_name_hint"))
    }
    @Test(expected = IllegalArgumentException::class)
    fun duplicateCallbackStateIsRejected() { p.query("state=first&state=second&code=sample") }
    @Test fun responseUsesOfficialStreamingContract() {
        val b = p.requestBody("sample-model", "historisk spørgsmål", true)
        assertFalse(b.getBoolean("store"))
        assertTrue(b.getBoolean("stream"))
        assertFalse(b.has("previous_response_id"))
        assertEquals("web_search", b.getJSONArray("tools").getJSONObject(0).getString("type"))
        assertEquals("required", b.getString("tool_choice"))
        assertFalse(b.has("max_tool_calls"))
        assertFalse(p.requestBody("sample", "question", false).has("tool_choice"))
        assertFalse(p.requestBody("sample", "question", false).has("tools"))
    }
    @Test fun validatesSignedIdentityAndNonce() {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val key = pair.public as RSAPublicKey
        val jwks = JSONObject().put("keys", JSONArray().put(JSONObject().put("kty", "RSA").put("kid", "fake")
            .put("n", p.b64(key.modulus.toByteArray())).put("e", p.b64(key.publicExponent.toByteArray()))))
        val head = p.b64(JSONObject().put("alg", "RS256").put("kid", "fake").toString().toByteArray())
        val claims = JSONObject().put("iss", p.ISSUER).put("aud", "oaiapp_test").put("sub", "fake-user")
            .put("iat", 1000).put("exp", 2000).put("nonce", "right")
        val payload = p.b64(claims.toString().toByteArray())
        val sig = Signature.getInstance("SHA256withRSA").apply { initSign(pair.private); update("$head.$payload".toByteArray()) }.sign()
        val jwt = "$head.$payload.${p.b64(sig)}"
        assertEquals("fake-user", p.verifiedIdentity(jwt, jwks, "oaiapp_test", "right", 1100).getString("sub"))
        assertTrue(runCatching { p.verifiedIdentity(jwt, jwks, "oaiapp_test", "wrong", 1100) }.isFailure)
        assertTrue(runCatching { p.verifiedIdentity(jwt, jwks, "oaiapp_other", "right", 1100) }.isFailure)
        assertTrue(runCatching { p.verifiedIdentity(jwt, jwks, "oaiapp_test", "right", 3000) }.isFailure)
        assertTrue(runCatching { p.verifiedIdentity("$head.${p.b64(claims.put("sub", "forged").toString().toByteArray())}.${p.b64(sig)}", jwks, "oaiapp_test", "right", 1100) }.isFailure)
    }
    @Test fun onlyCompletedResponsesAreSaved() {
        val stream = """data: {"type":"response.output_text.delta","delta":"Et svar"}

data: {"type":"response.completed","response":{"status":"completed","output":[]}}

"""
        assertEquals("Et svar", p.readResponse(StringReader(stream).buffered()).text)
    }
    @Test fun toolCallsAreCountedAndCitationLinksBoundToSearch() {
        val content = """{"type":"message","content":[{"type":"output_text","text":"Et fund","annotations":[{"type":"url_citation","title":"Historisk register","url":"https://example.org/historie"},{"type":"url_citation","title":"Ugyldigt","url":"javascript:alert(1)"}]}]}"""
        fun parse(items: String) = p.readResponse(StringReader("""data: {"type":"response.completed","response":{"status":"completed","output":[$items]}}

""").buffered())
        val actual = parse("""{"type":"web_search_call","status":"completed"},{"type":"web_search_call","status":"failed"},$content""")
        assertEquals(1, actual.webCalls)
        assertEquals("Et fund", actual.text)
        assertEquals(listOf("https://example.org/historie"), actual.sources.map { it.url })
        val noSearch = parse(content)
        assertEquals(0, noSearch.webCalls)
        assertTrue(noSearch.sources.isEmpty())
    }
    @Test(expected = PlanException::class)
    fun interruptedStreamIsRejected() {
        p.readResponse(StringReader("data: {\"type\":\"response.output_text.delta\",\"delta\":\"Delvist\"}\n\n").buffered())
    }
    @Test(expected = PlanException::class)
    fun errorAfterPartialTextIsRejected() {
        p.readResponse(StringReader("""data: {"type":"response.output_text.delta","delta":"Delvist"}

data: {"type":"response.failed","response":{"error":{"code":"subscription_sharing_usage_limit_exceeded"}}}

""").buffered())
    }
}
