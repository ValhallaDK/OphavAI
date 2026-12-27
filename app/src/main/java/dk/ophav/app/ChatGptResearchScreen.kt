package dk.ophav.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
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

@Composable
fun ChatGptResearchDialog(
    person: Person?,
    endpoint: String,
    token: String,
    onConnection: (String, String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (ResearchTask) -> Unit
) {
    var serverMode by rememberSaveable { mutableStateOf(false) }
    var question by rememberSaveable(person?.id) { mutableStateOf("") }
    var context by rememberSaveable(person?.id) { mutableStateOf(aiPersonContext(person)) }
    var deepSearch by rememberSaveable { mutableStateOf(true) }
    var sent by rememberSaveable { mutableStateOf(false) }
    var submittedQuestion by rememberSaveable { mutableStateOf("") }
    var answer by rememberSaveable { mutableStateOf("") }
    val androidContext = LocalContext.current

    if (serverMode) {
        AiResearchDialog(person, endpoint, token, onConnection, { serverMode = false }, onSave)
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ophav AI · ChatGPT") },
        text = {
            Column(
                Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(if (person == null) "Generel slægtsforskning" else "Undersøg ${person.name}", style = MaterialTheme.typography.titleMedium)
                Text("Privat beta · ingen server eller API-nøgle", color = MaterialTheme.colorScheme.secondary)
                if (!sent) {
                    Text("Ophav laver et specialiseret spørgsmål til din egen ChatGPT. Du sender det selv derinde og kopierer svaret tilbage.")
                    OutlinedTextField(question, { question = it.take(700) },
                        label = { Text("Hvad vil du undersøge?") },
                        placeholder = { Text("Fx: Find min tipoldefars dåb") },
                        modifier = Modifier.fillMaxWidth(), minLines = 2)
                    OutlinedTextField(context, { context = it.take(4000) },
                        label = { Text("Oplysninger til undersøgelsen") },
                        modifier = Modifier.fillMaxWidth(), minLines = 3)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = deepSearch, onCheckedChange = { deepSearch = it })
                        Text("Bed ChatGPT om dyb arkiv- og websøgning")
                    }
                    Text("Gennemgå oplysningerne før du kopierer. Brug helst historiske eller fiktive testdata. ChatGPT's adgang og svar afhænger af din konto.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { serverMode = true }) { Text("Avanceret · privat AI-server") }
                } else {
                    Text("1. Indsæt spørgsmålet i ChatGPT, og send det.\n2. Kopiér ChatGPTs svar.\n3. Vend tilbage til Ophav, og indsæt svaret her.")
                    OutlinedButton(onClick = {
                        copyAndOpenChatGpt(androidContext, chatGptResearchPrompt(submittedQuestion, context, deepSearch))
                    }, modifier = Modifier.fillMaxWidth()) { Text("Kopiér spørgsmålet og åbn ChatGPT igen") }
                    OutlinedTextField(answer, { answer = it.take(30000) },
                        label = { Text("Indsæt ChatGPTs svar") }, modifier = Modifier.fillMaxWidth(), minLines = 5)
                    OutlinedButton(onClick = {
                        val clipboard = androidContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = clipboard.primaryClip
                        val value = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).text?.toString() else null
                        if (!value.isNullOrBlank()) {
                            answer = value.take(30000)
                            if (value.length > 30000) Toast.makeText(androidContext, "Svaret er afkortet til 30.000 tegn", Toast.LENGTH_LONG).show()
                        } else Toast.makeText(androidContext, "Ingen kopieret tekst fundet", Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.fillMaxWidth()) { Text("Indsæt kopieret svar") }
                    Text("Resultatet gemmes som en forskningsopgave, ikke som verificerede fakta i stamtræet.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { sent = false; answer = "" }) { Text("Redigér spørgsmål") }
                }
            }
        },
        confirmButton = {
            if (sent) {
                TextButton(enabled = answer.isNotBlank(), onClick = {
                    onSave(ResearchTask(personId = person?.id.orEmpty(), question = submittedQuestion, result = chatGptResearchNotes(answer), status = "I gang"))
                }) { Text("Gem resultat") }
            } else {
                TextButton(enabled = question.isNotBlank(), onClick = {
                    val prompt = chatGptResearchPrompt(question, context, deepSearch)
                    submittedQuestion = question.trim()
                    sent = true
                    copyAndOpenChatGpt(androidContext, prompt)
                }) { Text("Kopiér og åbn ChatGPT") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Luk") } }
    )
}

private fun copyAndOpenChatGpt(context: Context, prompt: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Ophav forskningsspørgsmål", prompt)
    if (Build.VERSION.SDK_INT >= 24) {
        clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    }
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, "Spørgsmålet er kopieret. Indsæt det i ChatGPT.", Toast.LENGTH_LONG).show()
    val app = context.packageManager.getLaunchIntentForPackage("com.openai.chatgpt")
    if (app != null && runCatching { context.startActivity(app); true }.getOrDefault(false)) return
    if (!runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://chatgpt.com/"))); true
    }.getOrDefault(false)) {
        Toast.makeText(context, "Åbn ChatGPT manuelt og indsæt spørgsmålet.", Toast.LENGTH_LONG).show()
    }
}
