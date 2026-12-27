package dk.ophav.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun ConnectedChatGptResearchDialog(
    person: Person?,
    endpoint: String,
    token: String,
    onConnection: (String, String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (ResearchTask) -> Unit
) {
    var manual by rememberSaveable { mutableStateOf(false) }
    if (manual) {
        ChatGptResearchDialog(person, endpoint, token, onConnection, { manual = false }, onSave)
        return
    }
    val androidContext = LocalContext.current
    val plan = remember(androidContext) { ChatGptPlan(androidContext) }
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(PlanStatus("", false, false)) }
    var problem by remember { mutableStateOf("") }
    var work by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    var models by remember { mutableStateOf<List<PlanModel>>(emptyList()) }
    var selected by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var question by rememberSaveable(person?.id) { mutableStateOf("") }
    var context by rememberSaveable(person?.id) { mutableStateOf(aiPersonContext(person)) }
    var web by rememberSaveable { mutableStateOf(true) }
    var deep by rememberSaveable { mutableStateOf(true) }
    var consent by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<ResearchReport?>(null) }
    var liveText by remember { mutableStateOf("") }
    var livePasses by remember { mutableStateOf<List<ResearchPass>>(emptyList()) }
    var round by remember { mutableIntStateOf(0) }
    var submittedQuestion by rememberSaveable { mutableStateOf("") }
    var submittedModel by rememberSaveable { mutableStateOf("") }

    fun refreshStatus() {
        try { status = plan.status() }
        catch (e: PlanException) { problem = e.message.orEmpty() }
        catch (_: Exception) { problem = "Din lokale ChatGPT-forbindelse kunne ikke læses." }
    }
    fun run(label: String, block: suspend () -> Unit) {
        if (work.isNotEmpty()) return
        work = label
        problem = ""
        job = scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: PlanException) { problem = e.message.orEmpty(); refreshStatus() }
            catch (_: Exception) { problem = "Forbindelsen kunne ikke gennemføres. Kontrollér internetforbindelsen og prøv igen."; refreshStatus() }
            finally { work = ""; job = null }
        }
    }
    suspend fun loadModels() {
        models = plan.models()
        if (models.none { it.slug == selected }) selected = models.first().slug
    }
    LaunchedEffect(plan) {
        refreshStatus()
        if (status.sharing) run("Henter modeller…") { loadModels() }
    }

    if (confirmReset) {
        AlertDialog(onDismissRequest = { confirmReset = false },
            title = { Text("Nulstil ChatGPT-forbindelsen?") },
            text = { Text("Dette fjerner kun den lokale ChatGPT-forbindelse. Din slægtsforskning berøres ikke. Afbryd også Ophav i ChatGPTs indstillinger, hvis du vil tilbagekalde serverens tilladelse.") },
            confirmButton = { TextButton(onClick = {
                confirmReset = false
                plan.resetLocalConnection()
                models = emptyList(); selected = ""; status = PlanStatus("", false, false)
                problem = "Lokal forbindelse fjernet. Fjern eventuelt Ophav fra ChatGPTs loginforbindelser."
            }) { Text("Nulstil") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Annuller") } })
    }

    AlertDialog(
        onDismissRequest = { if (work.isEmpty()) onDismiss() },
        title = { Text("Ophav AI · ChatGPT") },
        text = {
            Column(Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (person == null) "Generel slægtsforskning" else "Undersøg ${person.name}",
                    style = MaterialTheme.typography.titleMedium)
                Text("Privat lokal beta · brug din egen ChatGPT-plan",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                if (status.connected) {
                    Text("Forbundet: ${status.email}", color = MaterialTheme.colorScheme.primary)
                    Text(if (status.sharing) "Brug af ChatGPT-planen er tilladt" else "AI-adgang er ikke tilladt endnu")
                }
                if (!status.sharing || models.isEmpty()) {
                    Button(enabled = work.isEmpty(), onClick = {
                        run("Afventer godkendelse i browseren…") {
                            status = plan.signIn()
                            models = emptyList()
                            if (status.sharing) loadModels()
                            else problem = "Du er logget ind, men har ikke givet Ophav tilladelse til at bruge din ChatGPT-plan."
                        }
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (status.connected) "Godkend adgang eller log ind igen" else "Continue with ChatGPT")
                    }
                    Text("Login foregår hos OpenAI i din browser. Ophav beder ikke om din adgangskode eller API-nøgle.",
                        style = MaterialTheme.typography.bodySmall)
                }
                if (status.sharing) {
                    OutlinedButton(enabled = work.isEmpty(), onClick = { run("Henter modeller…") { loadModels() } },
                        modifier = Modifier.fillMaxWidth()) { Text("Opdatér modeller") }
                    if (models.isNotEmpty()) {
                        Box {
                            OutlinedButton(enabled = work.isEmpty(), onClick = { menu = true },
                                modifier = Modifier.fillMaxWidth()) {
                                Text(models.find { it.slug == selected }?.name ?: "Vælg AI-model")
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                models.forEach { model -> DropdownMenuItem(text = { Text(model.name) }, onClick = {
                                    selected = model.slug; menu = false; report = null
                                }) }
                            }
                        }
                        if (report == null && work.isEmpty()) {
                            OutlinedTextField(question, { question = it.take(700); consent = false },
                                label = { Text("Hvad vil du undersøge?") },
                                placeholder = { Text("Fx navn og by – du behøver ikke kende årstal") },
                                modifier = Modifier.fillMaxWidth(), minLines = 2, enabled = work.isEmpty())
                            OutlinedTextField(context, { context = it.take(4000); consent = false },
                                label = { Text("Oplysninger til undersøgelsen") },
                                modifier = Modifier.fillMaxWidth(), minLines = 3, enabled = work.isEmpty())
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = web, onCheckedChange = { web = it; consent = false }, enabled = work.isEmpty())
                                Text("Søg aktivt efter historiske kilder")
                            }
                            if (web) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = deep, onCheckedChange = { deep = it; consent = false }, enabled = work.isEmpty())
                                    Text("Dyb undersøgelse")
                                }
                                Text(if (deep) "3–4 AI-kald: bred søgning, opfølgning og samlet rapport. Hvis der ingen kildecitationer er, søger agenten automatisk en ekstra gang. Foreløbige fund vises løbende."
                                    else "1 AI-kald med aktiv websøgning. Hurtigere, men færre muligheder for opfølgning.",
                                    style = MaterialTheme.typography.bodySmall)
                                Text("Vælg gerne en model med ræsonnering og websøgning. Adgang til arkiver afhænger af model og konto.",
                                    style = MaterialTheme.typography.bodySmall)
                            } else {
                                Text("Kun forskningsplan · ingen nye kilder søges.", style = MaterialTheme.typography.bodySmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = consent, onCheckedChange = { consent = it }, enabled = work.isEmpty())
                                Text("Jeg godkender at sende oplysningerne og eventuelle arbejdsnotater til OpenAI og bruge min ChatGPT-plan til ${if (web && deep) "3–4" else "1"} AI-kald.")
                            }
                        }
                    }
                }
                report?.let { result ->
                    Text("Forskningsresultat · $submittedModel", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(result.coverage, color = if (result.depth != ResearchDepth.PLAN && result.webCalls == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge)
                    Text(result.answer)
                    if (result.sources.isNotEmpty()) {
                        Text("Kilder fra webværktøjet (${result.sources.size})", style = MaterialTheme.typography.titleMedium)
                        result.sources.forEach { source ->
                            TextButton(onClick = {
                                if (safeResearchSource(source.url)) {
                                    if (!runCatching { androidContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source.url))); true }.getOrDefault(false)) {
                                        problem = "Linket kunne ikke åbnes."
                                    }
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text(source.title) }
                        }
                    } else if (result.depth != ResearchDepth.PLAN) {
                        Text("Ingen kildecitationer modtaget fra webværktøjet.", color = MaterialTheme.colorScheme.error)
                    }
                    Text("AI-fund er ikke verificeret af Ophav. Kontrollér kilderne, før du ændrer stamtræet.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        context = (context.take(1400) + "\n\nTidligere AI-spor (ubekræftede):\n" + result.answer.take(1900) +
                            "\nKilder: " + result.sources.take(4).joinToString(" | ") { it.url }).take(4000)
                        report = null; livePasses = emptyList(); liveText = ""; consent = false
                    }) { Text("Undersøg videre fra disse spor") }
                    TextButton(onClick = { report = null; livePasses = emptyList(); liveText = ""; consent = false }) { Text("Ny undersøgelse") }
                }
                if (work.isNotBlank()) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(work, style = MaterialTheme.typography.bodySmall)
                    if (livePasses.isNotEmpty() || liveText.isNotBlank()) {
                        Text("Live · foreløbige fund", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        if (liveText.isNotBlank()) {
                            Text("Agenten skriver nu…", style = MaterialTheme.typography.labelLarge)
                            Text(liveText.takeLast(16000))
                        }
                        livePasses.forEachIndexed { index, pass ->
                            Text("Søgerunde ${index + 1} · ${pass.webCalls} afsluttede webkald", style = MaterialTheme.typography.labelLarge)
                            Text(pass.text.take(16000))
                            pass.sources.forEach { source ->
                                TextButton(onClick = {
                                    if (safeResearchSource(source.url)) runCatching { androidContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source.url))) }
                                }) { Text(source.title) }
                            }
                        }
                    }
                    TextButton(onClick = { job?.cancel(); consent = false }) { Text("Annuller") }
                }
                if (problem.isNotBlank()) Text(problem, color = MaterialTheme.colorScheme.error)
                TextButton(enabled = work.isEmpty(), onClick = { plan.usage() }) { Text("Administrér ChatGPT-forbrug") }
                if (status.connected && status.sharing && models.isNotEmpty()) TextButton(enabled = work.isEmpty(), onClick = {
                    run("Afventer godkendelse i browseren…") {
                        status = plan.signIn()
                        models = emptyList()
                        if (status.sharing) loadModels()
                    }
                }) { Text("Log ind igen") }
                if (status.connected) TextButton(enabled = work.isEmpty(), onClick = {
                    run("Logger ud…") {
                        val revoked = plan.signOut()
                        status = plan.status(); models = emptyList(); selected = ""
                        if (!revoked) problem = "Du er logget ud lokalt, men tilbagekaldelse hos OpenAI blev ikke bekræftet. Afbryd Ophav i ChatGPTs indstillinger."
                    }
                }) { Text("Log ud") }
                TextButton(enabled = work.isEmpty(), onClick = { confirmReset = true }) { Text("Nulstil lokal loginforbindelse") }
                TextButton(enabled = work.isEmpty(), onClick = { manual = true }) { Text("Alternativ: manuel ChatGPT eller privat server") }
            }
        },
        confirmButton = {
            val result = report
            if (result != null) {
                TextButton(enabled = work.isEmpty(), onClick = {
                    onSave(ResearchTask(personId = person?.id.orEmpty(), question = submittedQuestion, result = result.notes(submittedModel), status = "I gang"))
                }) { Text(if (result.partial) "Gem delresultat" else "Gem resultat") }
            } else {
                TextButton(enabled = work.isEmpty() && status.sharing && models.any { it.slug == selected } && question.isNotBlank() && consent,
                    onClick = {
                        val selectedModel = models.first { it.slug == selected }
                        val q = question.trim()
                        val c = context.trim()
                        val depth = when {
                            !web -> ResearchDepth.PLAN
                            deep -> ResearchDepth.DEEP
                            else -> ResearchDepth.QUICK
                        }
                        submittedQuestion = q
                        submittedModel = selectedModel.name
                        consent = false
                        liveText = ""; livePasses = emptyList(); round++
                        run("Starter undersøgelsen…") {
                            try {
                                report = DeepResearch.run(q, c, depth,
                                    onProgress = { work = it; liveText = ""; round++ },
                                    onPass = { pass -> livePasses = livePasses + pass; liveText = ""; round++ }
                                ) { instructions, input, search ->
                                    val currentRound = round
                                    plan.research(selectedModel.slug, instructions, input, search) { text ->
                                        scope.launch { if (round == currentRound && work.isNotEmpty()) liveText = text }
                                    }
                                }
                            } finally {
                                if (report == null) report = DeepResearch.partialReport(depth, livePasses)
                                round++; liveText = ""; livePasses = emptyList()
                            }
                        }
                    }) { Text(if (web && deep) "Start dyb undersøgelse" else "Start undersøgelse") }
            }
        },
        dismissButton = { TextButton(enabled = work.isEmpty(), onClick = onDismiss) { Text("Luk") } }
    )
}
