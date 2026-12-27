package dk.ophav.app

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AiResearchDialog(
    person: Person?,
    endpoint: String,
    token: String,
    onConnection: (String, String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (ResearchTask) -> Unit
) {
    var server by remember { mutableStateOf(endpoint) }
    var accessToken by remember { mutableStateOf(token) }
    var showSettings by remember { mutableStateOf(endpoint.isBlank() || token.isBlank()) }
    var question by remember(person?.id) { mutableStateOf("") }
    var context by remember(person?.id) { mutableStateOf(aiPersonContext(person)) }
    var mode by remember { mutableStateOf("plan") }
    var consent by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<AiResearchResult?>(null) }
    var error by remember { mutableStateOf("") }
    var submittedQuestion by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val connectionValid = server.isNotBlank() && accessToken.length >= 32 &&
        runCatching { AiResearchClient.endpoint(server) }.isSuccess && accessToken.none { it.isWhitespace() }
    val editable = !running && result == null
    val canSend = editable && connectionValid && consent && question.isNotBlank() && question.length <= 700 && context.length <= 4000

    AlertDialog(
        onDismissRequest = { if (!running) onDismiss() },
        title = { Text("Ophav AI · Forskningsassistent") },
        text = {
            Column(
                Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (result == null) {
                    Text(if (person == null) "Generel slægtsforskning" else "Undersøg ${person.name}", style = MaterialTheme.typography.titleMedium)
                    Text(if (connectionValid) "Serveradresse og beta-adgangskode er angivet." else "AI-serveren er endnu ikke forbundet.",
                        color = MaterialTheme.colorScheme.secondary)
                    TextButton(onClick = { showSettings = !showSettings }, enabled = !running) {
                        Text(if (showSettings) "Skjul serverindstillinger" else "Serverindstillinger")
                    }
                    if (showSettings) {
                        OutlinedTextField(
                            server, { server = it; consent = false },
                            label = { Text("Serverens HTTPS-adresse") },
                            placeholder = { Text("https://ophav.eksempel.dk") },
                            modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !running
                        )
                        OutlinedTextField(
                            accessToken, { accessToken = it; consent = false },
                            label = { Text("Beta-adgangskode") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !running
                        )
                        Text("Adgangskoden gemmes kun i denne app-session. Brug ikke din OpenAI API-nøgle her.", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(question, { question = it.take(700); consent = false },
                        label = { Text("Hvad vil du undersøge?") },
                        placeholder = { Text("Fx: Find mulige kilder til min tipoldefars dåb") },
                        modifier = Modifier.fillMaxWidth(), minLines = 2, enabled = !running)
                    OutlinedTextField(context, { context = it.take(4000); consent = false },
                        label = { Text("Oplysninger der må sendes") },
                        modifier = Modifier.fillMaxWidth(), minLines = 3, enabled = !running)
                    Text("Undersøgelsestype", style = MaterialTheme.typography.titleSmall)
                    listOf("plan" to "Forskningsplan uden søgning", "web" to "Offentlig websøgning (hvis aktiveret)").forEach { (value, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            RadioButton(selected = mode == value, onClick = { mode = value; consent = false }, enabled = !running)
                            Text(label)
                        }
                    }
                    if (mode == "web") Text("Søg kun med offentlige, historiske oplysninger. Der er ikke adgang til lukkede arkivalier.", style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = consent, onCheckedChange = { consent = it }, enabled = !running)
                        Text("Jeg har gennemgået teksten og accepterer, at den sendes til den angivne server og AI-tjenesten.")
                    }
                    if (running) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text("Undersøger… dette kan tage op til 90 sekunder.")
                    }
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                } else {
                    val report = result!!
                    Text(if (report.mode == "web") "${report.webCalls} afsluttede websøgninger" else "Forskningsplan • ingen arkivsøgning",
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                    if (report.incomplete) Text("Svaret er ufuldstændigt på grund af budgetgrænsen.", color = MaterialTheme.colorScheme.error)
                    if (report.mode == "web" && report.citations.isEmpty()) Text("Ingen kontrollerbare kildehenvisninger modtaget. Betragt svaret som et spor.")
                    val linkColor = MaterialTheme.colorScheme.secondary
                    val annotated = buildAnnotatedString {
                        append(report.answer)
                        var lastEnd = 0
                        report.citations.sortedBy { it.start }.forEach { cite ->
                            if (cite.start >= lastEnd) {
                                addLink(LinkAnnotation.Url(cite.url, TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))), cite.start, cite.end)
                                lastEnd = cite.end
                            }
                        }
                    }
                    Text(annotated)
                    if (report.citations.isNotEmpty()) {
                        Text("Kildehenvisninger", style = MaterialTheme.typography.titleMedium)
                        report.citations.distinctBy { it.url }.forEach { c ->
                            ArchiveLink(c.title, c.url)
                        }
                    }
                    Text("AI-resultater og kildehenvisninger skal kontrolleres, før de bruges som dokumentation.", style = MaterialTheme.typography.bodySmall)
                    if (report.model.isNotBlank()) Text("${report.model} · ${report.inputTokens + report.outputTokens} tokens", style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            if (result != null) {
                TextButton(onClick = {
                    onSave(ResearchTask(personId = person?.id.orEmpty(), question = submittedQuestion,
                        result = researchResultNotes(result!!), status = "I gang"))
                }) { Text("Gem som forskningsopgave") }
            } else {
                TextButton(enabled = canSend, onClick = {
                    // Freeze precisely the fields that the user reviewed before transmission.
                    val request = AiResearchRequest(question, context, mode)
                    val selectedServer = server.trim()
                    val selectedToken = accessToken.trim()
                    onConnection(selectedServer, selectedToken)
                    submittedQuestion = question.trim()
                    running = true
                    error = ""
                    scope.launch {
                        try {
                            result = withContext(Dispatchers.IO) { AiResearchClient.research(selectedServer, selectedToken, request) }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (problem: IllegalStateException) {
                            error = problem.message ?: "Serveren kunne ikke svare."
                        } catch (_: Exception) {
                            error = "Forbindelsen eller AI-svaret var ugyldigt. Kontrollér serveradresse og netværk."
                        } finally {
                            running = false
                            consent = false
                        }
                    }
                }) { Text("Start undersøgelse") }
            }
        },
        dismissButton = { TextButton(enabled = !running, onClick = onDismiss) { Text("Luk") } }
    )
}

@Composable
fun ArchiveLink(title: String, url: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(context, "Kunne ikke åbne linket", Toast.LENGTH_SHORT).show()
        }
    }, modifier = modifier.fillMaxWidth()) {
        Text(title, modifier = Modifier.weight(1f))
        Text("↗")
    }
}

@Composable
fun ArchiveDirectory() {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Danske arkiver", style = MaterialTheme.typography.titleLarge)
            Text("Kirkebøger, folketællinger, avisarkiver og lokalhistorie. Åbner de originale tjenester.", style = MaterialTheme.typography.bodyMedium)
            ArchiveLink("Arkivalieronline", "https://arkivalieronline.rigsarkivet.dk/da/")
            ArchiveLink("Rigsarkivet · Søg i Samlingerne", "https://soeg.rigsarkivet.dk/")
            ArchiveLink("Link Lives", "https://link-lives.dk/")
            ArchiveLink("Mediestream · historiske aviser", "https://www2.statsbiblioteket.dk/mediestream/")
            ArchiveLink("Arkiv.dk · lokalarkiver", "https://arkiv.dk/")
            Text("Adgangen afhænger af det enkelte arkiv. Ikke alle opslag er søgbare eller tilgængelige online.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
