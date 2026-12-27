package dk.ophav.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import androidx.browser.customtabs.CustomTabsIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal object ChatGptPlanProtocol {
    const val ISSUER = "https://auth.openai.com"
    const val AUTHORIZE = "$ISSUER/api/accounts/authorize"
    const val TOKEN = "$ISSUER/api/accounts/oauth/token"
    const val JWKS = "$ISSUER/.well-known/jwks.json"
    const val RESOURCE = "https://api.openai.com/v1"
    const val DYNAMIC = "dynamic_agent_client"
    const val DIRECT = "chatgpt.tokens.use.direct"
    const val SCOPES = "openid profile email offline_access resource.invoke chatgpt.tokens.use.direct"
    const val PATH = "/auth/callback"
    private val random = SecureRandom()
    fun b64(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    fun unb64(value: String) = Base64.getUrlDecoder().decode(value)
    fun randomValue() = b64(ByteArray(32).also { random.nextBytes(it) })
    fun challenge(verifier: String) = b64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
    fun equal(left: String, right: String) = MessageDigest.isEqual(left.toByteArray(Charsets.UTF_8), right.toByteArray(Charsets.UTF_8))
    fun form(values: Map<String, String>) = values.entries.joinToString("&") {
        URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8")
    }
    fun query(raw: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        for (pair in raw.split('&').filter { it.isNotEmpty() }) {
            val parts = pair.split('=', limit = 2)
            val key = URLDecoder.decode(parts[0], "UTF-8")
            require(!result.containsKey(key)) { "Ugyldigt login-svar." }
            result[key] = URLDecoder.decode(parts.getOrElse(1) { "" }, "UTF-8")
        }
        return result
    }
    fun authorizeUrl(client: String, host: String, redirect: String, state: String, nonce: String, verifier: String, consent: Boolean): String {
        val values = linkedMapOf("client_id" to client, "ext_agent_host_id" to host,
            "response_type" to "code", "redirect_uri" to redirect, "scope" to SCOPES,
            "resource" to RESOURCE, "state" to state, "nonce" to nonce,
            "code_challenge_method" to "S256", "code_challenge" to challenge(verifier))
        if (client == DYNAMIC) values["agent_name_hint"] = "Ophav"
        if (consent && client != DYNAMIC) values["prompt"] = "consent"
        return "$AUTHORIZE?${form(values)}"
    }
    fun issuedClient(value: String) = value.matches(Regex("oaiapp_[A-Za-z0-9_-]{1,250}"))

    /** Full verification of the signed OpenAI identity before accepting credentials. */
    fun verifiedIdentity(jwt: String, jwks: JSONObject, client: String, nonce: String, now: Long): JSONObject {
        require(jwt.length <= 65536)
        val pieces = jwt.split('.')
        require(pieces.size == 3)
        val header = JSONObject(String(unb64(pieces[0]), Charsets.UTF_8))
        require(header.optString("alg") == "RS256" && header.optString("kid").isNotBlank())
        val keys = jwks.getJSONArray("keys")
        val matches = (0 until keys.length()).map { keys.getJSONObject(it) }.filter { it.optString("kid") == header.getString("kid") }
        require(matches.size == 1)
        val key = matches.single()
        require(key.optString("kty") == "RSA" && key.optString("alg", "RS256") == "RS256" && key.optString("use", "sig") == "sig")
        val n = BigInteger(1, unb64(key.getString("n")))
        val e = BigInteger(1, unb64(key.getString("e")))
        require(n.bitLength() >= 2048)
        val publicKey = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(n, e))
        val verifier = Signature.getInstance("SHA256withRSA")
        verifier.initVerify(publicKey)
        verifier.update((pieces[0] + "." + pieces[1]).toByteArray(Charsets.US_ASCII))
        require(verifier.verify(unb64(pieces[2])))
        val claims = JSONObject(String(unb64(pieces[1]), Charsets.UTF_8))
        require(claims.getString("iss") == ISSUER && claims.getString("sub").isNotBlank())
        val aud = claims.get("aud")
        val audiences = when (aud) {
            is String -> listOf(aud)
            is JSONArray -> (0 until aud.length()).map { aud.getString(it) }
            else -> emptyList()
        }
        require(client in audiences && (audiences.size == 1 || claims.optString("azp") == client))
        require(!claims.has("azp") || claims.getString("azp") == client)
        require(claims.getLong("exp") > now - 5 && claims.getLong("iat") <= now + 5)
        require(!claims.has("nbf") || claims.getLong("nbf") <= now + 5)
        require(equal(claims.getString("nonce"), nonce))
        return claims
    }

    fun requestBody(model: String, prompt: String, search: Boolean, instructions: String = ""): JSONObject =
        JSONObject().put("model", model)
            .put("input", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
            .put("store", false).put("stream", true).apply {
                if (instructions.isNotBlank()) put("instructions", instructions)
                if (search) {
                    put("tools", JSONArray().put(JSONObject().put("type", "web_search")))
                    put("tool_choice", "required")
                }
            }

    /** Count completed provider tool calls; never infer that search happened from model prose. */
    fun readResponse(reader: BufferedReader, onText: (String) -> Unit = {}): ResearchPass {
        val text = StringBuilder()
        val sources = linkedMapOf<String, WebResearchSource>()
        var completed = false
        var webCalls = 0
        var eventData = StringBuilder()
        var lastTextUpdate = 0L
        fun handle() {
            if (eventData.isEmpty()) return
            val data = eventData.toString()
            eventData = StringBuilder()
            if (data == "[DONE]") return
            val event = JSONObject(data)
            when (event.optString("type")) {
                "response.output_text.delta" -> {
                    val delta = event.optString("delta")
                    if (text.length + delta.length > 200000) throw PlanException("Svaret er for langt. Afgræns undersøgelsen.")
                    text.append(delta)
                    val now = System.nanoTime()
                    if (lastTextUpdate == 0L || now - lastTextUpdate >= 250_000_000L) {
                        onText(text.toString())
                        lastTextUpdate = now
                    }
                }
                "response.failed", "response.incomplete", "error" -> {
                    val error = event.optJSONObject("response")?.optJSONObject("error") ?: event.optJSONObject("error") ?: event
                    throw PlanException(errorDescription(error.optString("code"), 0))
                }
                "response.completed" -> {
                    val response = event.getJSONObject("response")
                    if (response.optString("status", "completed") != "completed") throw PlanException("Undersøgelsen blev ikke fuldført.")
                    val output = response.optJSONArray("output") ?: JSONArray()
                    val completedText = mutableListOf<String>()
                    for (i in 0 until output.length()) {
                        val item = output.optJSONObject(i) ?: continue
                        if (item.optString("type") == "web_search_call" && item.optString("status") == "completed") webCalls++
                        if (item.optString("type") != "message") continue
                        val content = item.optJSONArray("content") ?: continue
                        for (j in 0 until content.length()) {
                            val part = content.optJSONObject(j) ?: continue
                            if (part.optString("type") != "output_text") continue
                            completedText.add(part.optString("text"))
                            val annotations = part.optJSONArray("annotations") ?: continue
                            for (k in 0 until annotations.length()) {
                                val a = annotations.optJSONObject(k) ?: continue
                                if (a.optString("type") == "url_citation") {
                                    val url = a.optString("url")
                                    if (safeResearchSource(url) && sources.size < 40) {
                                        sources[url] = WebResearchSource(a.optString("title").ifBlank { url }.take(250), url)
                                    }
                                }
                            }
                        }
                    }
                    if (text.isBlank()) text.append(completedText.joinToString("\n\n"))
                    if (text.length > 200000) throw PlanException("Svaret er for langt. Afgræns undersøgelsen.")
                    completed = true
                }
            }
        }
        while (!completed) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) handle()
            else if (line.startsWith("data:")) {
                if (eventData.isNotEmpty()) eventData.append('\n')
                eventData.append(line.substring(5).trimStart())
                if (eventData.length > 2_000_000) throw PlanException("Svarhændelsen er for stor.")
            }
        }
        if (!completed) handle()
        if (!completed || text.isBlank()) throw PlanException("ChatGPT-svaret blev ikke fuldført. Prøv igen.")
        onText(text.toString())
        return ResearchPass(text.toString(), webCalls, if (webCalls > 0) sources.values.toList() else emptyList())
    }

    fun errorDescription(code: String, status: Int): String = when {
        code == "subscription_sharing_usage_limit_exceeded" || status == 429 -> "ChatGPT-brugsgrænsen er nået. Se din brugsoversigt i ChatGPT."
        code == "subscription_sharing_user_not_eligible" -> "Denne konto eller dette arbejdsområde kan ikke dele ChatGPT-planen."
        code == "subscription_sharing_unsupported_capability" -> "Den valgte funktion understøttes ikke af modellen eller ChatGPT-planen. Vælg en model med websøgning, eller brug manuel ChatGPT. En plan uden web finder ikke nye kilder."
        status == 401 -> "Forbindelsen blev afvist. Prøv at logge ind igen."
        status == 403 -> "ChatGPT afviste adgangen. Kontrollér kontoens tilladelse."
        status == 503 -> "ChatGPT er midlertidigt utilgængelig. Prøv senere."
        else -> "ChatGPT kunne ikke fuldføre anmodningen" + if (status > 0) " (HTTP $status)." else "."
    }
}

internal class PlanException(message: String): Exception(message)
internal data class PlanModel(val slug: String, val name: String)
internal data class PlanStatus(val email: String, val connected: Boolean, val sharing: Boolean)
private class PlanSession(val json: JSONObject) {
    val client get() = json.getString("client_id")
    val email get() = json.optString("email")
    val subject get() = json.getString("sub")
    val access get() = json.optString("access_token")
    val refresh get() = json.optString("refresh_token")
    val sharing get() = json.optString("scope").split(Regex("\\s+")).contains(ChatGptPlanProtocol.DIRECT)
    val expires get() = json.optLong("expires_at")
}

/** Credentials are encrypted by an Android Keystore key; excluded from Ophav backups. */
private class PlanVault(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "chatgpt-session.bin"))
    private val alias = "ophav.chatgpt.session.v1"
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            generateKey()
        }
    }
    fun load(): PlanSession? {
        if (!file.baseFile.exists()) return null
        return try {
            val bytes = file.readFully()
            require(bytes.size > 12)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            PlanSession(JSONObject(String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)))
        } catch (_: Exception) { throw PlanException("Den gemte ChatGPT-forbindelse kan ikke læses. Nulstil forbindelsen, og log ind igen.") }
    }
    fun save(session: PlanSession) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        check(cipher.iv.size == 12)
        val bytes = cipher.iv + cipher.doFinal(session.json.toString().toByteArray(Charsets.UTF_8))
        val out = file.startWrite()
        try { out.write(bytes); file.finishWrite(out) }
        catch (e: Exception) { file.failWrite(out); throw e }
    }
    fun erase() { file.delete() }
}

internal class ChatGptPlan(private val context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("ophav_chatgpt", Context.MODE_PRIVATE)
    private val vault = PlanVault(app)
    private val p = ChatGptPlanProtocol
    private fun host(): String = prefs.getString("host", null) ?: ("urn:uuid:" + UUID.randomUUID()).also {
        check(prefs.edit().putString("host", it).commit())
    }
    fun status(): PlanStatus {
        val s = vault.load() ?: return PlanStatus("", false, false)
        return PlanStatus(s.email.ifBlank { "ChatGPT-konto" }, s.access.isNotBlank(), s.access.isNotBlank() && s.sharing)
    }
    private fun checked(url: String, method: String = "GET", token: String? = null, body: String? = null, form: Boolean = false): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false
        c.connectTimeout = 15000
        c.readTimeout = if (url.endsWith("/responses")) 180000 else 30000
        c.requestMethod = method
        c.setRequestProperty("Accept", if (url.endsWith("/responses")) "text/event-stream" else "application/json")
        if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
        try {
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", if (form) "application/x-www-form-urlencoded" else "application/json")
                val bytes = body.toByteArray(Charsets.UTF_8)
                c.setFixedLengthStreamingMode(bytes.size)
                c.outputStream.use { it.write(bytes) }
            }
            return c
        } catch (e: Exception) { c.disconnect(); throw e }
    }
    private fun readBounded(input: InputStream, limit: Int = 1_000_000): String = input.use {
        val out = java.io.ByteArrayOutputStream()
        val bytes = ByteArray(8192)
        while (true) {
            val n = it.read(bytes)
            if (n < 0) break
            require(out.size() + n <= limit)
            out.write(bytes, 0, n)
        }
        out.toString("UTF-8")
    }
    private class HttpFailure(val status: Int, val code: String): Exception()
    private fun checkResponse(c: HttpURLConnection) {
        val status = c.responseCode
        if (status !in 200..299) {
            val json = runCatching { JSONObject(readBounded(c.errorStream ?: throw IllegalStateException())) }.getOrNull()
            val code = json?.optJSONObject("error")?.optString("code") ?: json?.optString("error") ?: ""
            throw HttpFailure(status, code)
        }
    }
    private fun jsonRequest(url: String, method: String = "GET", token: String? = null, body: String? = null, form: Boolean = false): JSONObject {
        val c = checked(url, method, token, body, form)
        try { checkResponse(c); return JSONObject(readBounded(c.inputStream)) }
        finally { c.disconnect() }
    }
    private fun tokenRequest(values: Map<String, String>): JSONObject =
        jsonRequest(p.TOKEN, "POST", body = p.form(values), form = true)

    suspend fun signIn() = withContext(Dispatchers.IO) {
        val old = vault.load()
        val client = old?.client ?: prefs.getString("pending_client", null) ?: p.DYNAMIC
        val state = p.randomValue()
        val nonce = p.randomValue()
        val verifier = p.randomValue()
        ServerSocket().use { listener ->
            listener.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 4)
            listener.soTimeout = 1000
            val redirect = "http://127.0.0.1:${listener.localPort}${p.PATH}"
            val authUri = p.authorizeUrl(client, host(), redirect, state, nonce, verifier, old != null && !old.sharing)
            withContext(Dispatchers.Main) { CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(authUri)) }
            val deadline = android.os.SystemClock.elapsedRealtime() + 10 * 60 * 1000
            var callback: Map<String, String>? = null
            while (callback == null && android.os.SystemClock.elapsedRealtime() < deadline) {
                currentCoroutineContext().ensureActive()
                val socket = try { listener.accept() } catch (_: SocketTimeoutException) { continue }
                socket.use { peer ->
                    peer.soTimeout = 2000
                    try {
                        val input = peer.getInputStream()
                        val line = StringBuilder()
                        while (line.length < 32768) {
                            val next = input.read()
                            if (next == -1 || next == 10) break
                            if (next != 13) line.append(next.toChar())
                        }
                        val fragments = line.toString().split(' ')
                        val uri = if (fragments.size == 3 && fragments[0] == "GET") URI(fragments[1]) else null
                        val params = if (uri?.rawPath == p.PATH && !uri.isAbsolute) p.query(uri.rawQuery.orEmpty()) else emptyMap()
                        val valid = p.equal(params["state"].orEmpty(), state) && (params["code"]?.isNotBlank() == true || params["error"]?.isNotBlank() == true)
                        if (valid) callback = params
                        // No authorization code, credential, or browser data is reflected.
                        val body = if (valid) "Du kan nu vende tilbage til Ophav. Login valideres i appen." else "Ugyldig anmodning."
                        val bytes = body.toByteArray(Charsets.UTF_8)
                        val header = "HTTP/1.1 ${if (valid) "200 OK" else "400 Bad Request"}\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n"
                        peer.getOutputStream().apply { write(header.toByteArray(Charsets.US_ASCII)); write(bytes); flush() }
                    } catch (_: Exception) { /* Ignore malformed non-OAuth requests. */ }
                }
            }
            val params = callback ?: throw PlanException("Login udløb. Prøv igen.")
            if (params.containsKey("error")) throw PlanException("ChatGPT-login blev afbrudt eller ikke godkendt.")
            val issued = params["client_id"] ?: client
            if (!p.issuedClient(issued) || (client != p.DYNAMIC && issued != client)) throw PlanException("ChatGPT returnerede ikke en gyldig registrering.")
            if (old == null) check(prefs.edit().putString("pending_client", issued).commit())
            val data = try {
                tokenRequest(mapOf("grant_type" to "authorization_code", "client_id" to issued,
                    "code" to params.getValue("code"), "code_verifier" to verifier, "redirect_uri" to redirect, "resource" to p.RESOURCE))
            } catch (e: HttpFailure) { throw PlanException(p.errorDescription(e.code, e.status)) }
            require(data.optString("token_type").equals("Bearer", true))
            val idToken = data.getString("id_token")
            val identity = try { p.verifiedIdentity(idToken, jsonRequest(p.JWKS), issued, nonce, System.currentTimeMillis() / 1000) }
            catch (_: Exception) { throw PlanException("ChatGPT-identiteten kunne ikke verificeres. Forsøg et nyt login.") }
            if (old != null && identity.getString("sub") != old.subject) throw PlanException("Dette er ikke den tidligere forbundne konto.")
            val session = JSONObject().put("client_id", issued).put("email", identity.optString("email"))
                .put("sub", identity.getString("sub")).put("id_token", idToken)
                .put("access_token", data.getString("access_token")).put("refresh_token", data.optString("refresh_token"))
                .put("scope", data.optString("scope")).put("expires_at", System.currentTimeMillis() + data.getLong("expires_in") * 1000)
            require(session.getString("access_token").isNotBlank() && data.getLong("expires_in") > 0)
            currentCoroutineContext().ensureActive()
            vault.save(PlanSession(session))
            prefs.edit().remove("pending_client").apply()
            status()
        }
    }

    private fun clearTokens(s: PlanSession) {
        vault.save(PlanSession(JSONObject().put("client_id", s.client).put("sub", s.subject).put("email", s.email)))
    }
    private fun access(): String {
        val s = vault.load() ?: throw PlanException("Log ind med ChatGPT først.")
        if (!s.sharing || s.access.isBlank()) throw PlanException("Tillad brug af din ChatGPT-plan først.")
        if (s.expires > System.currentTimeMillis() + 60000) return s.access
        if (s.refresh.isBlank()) { clearTokens(s); throw PlanException("Login er udløbet. Log ind igen.") }
        val fresh = try { tokenRequest(mapOf("grant_type" to "refresh_token", "client_id" to s.client, "refresh_token" to s.refresh, "resource" to p.RESOURCE)) }
        catch (e: HttpFailure) {
            if (e.code in setOf("invalid_grant", "invalid_refresh_token", "token_expired", "refresh_token_expired", "refresh_token_invalidated", "refresh_token_reused")) {
                clearTokens(s); throw PlanException("Din ChatGPT-forbindelse er udløbet. Log ind igen.")
            }
            throw PlanException(p.errorDescription(e.code, e.status))
        }
        require(fresh.optString("token_type").equals("Bearer", true))
        require(fresh.getString("access_token").isNotBlank() && fresh.getLong("expires_in") > 0)
        s.json.put("access_token", fresh.getString("access_token"))
            .put("refresh_token", fresh.optString("refresh_token", s.refresh))
            .put("scope", fresh.optString("scope", s.json.optString("scope")))
            .put("expires_at", System.currentTimeMillis() + fresh.getLong("expires_in") * 1000)
        vault.save(s)
        if (!s.sharing) throw PlanException("ChatGPT-planens tilladelse er ikke længere aktiv.")
        return s.access
    }
    suspend fun models(): List<PlanModel> = withContext(Dispatchers.IO) {
        try {
            val data = jsonRequest(p.RESOURCE + "/models", token = access()).getJSONArray("models")
            (0 until data.length()).map { data.getJSONObject(it) }.filter { it.optString("visibility") == "list" }
                .map { PlanModel(it.getString("slug"), it.optString("display_name", it.getString("slug"))) }
                .also { if (it.isEmpty()) throw PlanException("Ingen AI-modeller er tilgængelige for denne konto.") }
        } catch (e: HttpFailure) { throw PlanException(p.errorDescription(e.code, e.status)) }
    }
    suspend fun research(model: String, instructions: String, prompt: String, web: Boolean, onText: (String) -> Unit = {}): ResearchPass = withContext(Dispatchers.IO) {
        val c = checked(p.RESOURCE + "/responses", "POST", access(), p.requestBody(model, prompt, web, instructions).toString())
        try {
            checkResponse(c)
            val scope = currentCoroutineContext()
            c.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
                p.readResponse(r) { value -> scope.ensureActive(); onText(value) }
            }
        } catch (e: HttpFailure) { throw PlanException(p.errorDescription(e.code, e.status)) }
        finally { c.disconnect() }
    }

    suspend fun signOut(): Boolean = withContext(Dispatchers.IO) {
        val s = vault.load() ?: return@withContext true
        var revoked = s.refresh.isBlank() && s.access.isBlank()
        if (s.refresh.isNotBlank()) {
            revoked = runCatching {
                val endpoint = jsonRequest(p.ISSUER + "/.well-known/openid-configuration").getString("revocation_endpoint")
                val uri = URI(endpoint)
                require(uri.scheme == "https" && uri.host == "auth.openai.com" && uri.userInfo == null && uri.port in listOf(-1, 443))
                val c = checked(endpoint, "POST", body = p.form(mapOf("token" to s.refresh, "token_type_hint" to "refresh_token", "client_id" to s.client)), form = true)
                try { checkResponse(c); true } finally { c.disconnect() }
            }.getOrDefault(false)
        }
        clearTokens(s)
        revoked
    }
    fun resetLocalConnection() {
        vault.erase()
        prefs.edit().remove("pending_client").commit()
    }
    fun usage() { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://chatgpt.com/settings/usage"))) }
}
