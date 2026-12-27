package dk.ophav.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp

@Composable
fun ResearchTaskCard(
    task: ResearchTask,
    person: Person?,
    onEdit: () -> Unit,
    onStatus: (String) -> Unit
) {
    Card(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(task.question, style = MaterialTheme.typography.titleLarge)
            Text(person?.name ?: "Generel opgave", color = MaterialTheme.colorScheme.secondary)
            Text("${task.status} · ${task.priority} prioritet", style = MaterialTheme.typography.labelLarge)
            if (task.plan.isNotBlank()) Text(task.plan, maxLines = 3)
            if (task.result.isNotBlank()) Text("Resultat: ${task.result}", maxLines = 3)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (task.status == "Åben") TextButton(onClick = { onStatus("I gang") }) { Text("Start") }
                if (task.status == "I gang") TextButton(onClick = { onStatus("Afsluttet") }) { Text("Afslut") }
                if (task.status == "Afsluttet") TextButton(onClick = { onStatus("Åben") }) { Text("Genåbn") }
                TextButton(onClick = onEdit) { Text("Rediger") }
            }
        }
    }
}

@Composable
fun ResearchTaskDialog(
    task: ResearchTask,
    people: List<Person>,
    onDismiss: () -> Unit,
    onSave: (ResearchTask) -> Unit,
    onDelete: (() -> Unit)?
) {
    var draft by remember(task.id) { mutableStateOf(task) }
    var deletePrompt by remember(task.id) { mutableStateOf(false) }
    var copyPrompt by remember(task.id) { mutableStateOf(false) }
    var copied by remember(task.id) { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Forskningsopgave") },
        text = {
            Column(
                Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ParentPicker("Person", draft.personId, people, emptyLabel = "Ingen tilknyttet") { draft = draft.copy(personId = it) }
                OutlinedTextField(draft.question, { draft = draft.copy(question = it) },
                    label = { Text("Hvad vil du finde?") }, modifier = Modifier.fillMaxWidth())
                ResearchOption("Prioritet", taskPriorities, draft.priority) { draft = draft.copy(priority = it) }
                ResearchOption("Status", taskStatuses, draft.status) { draft = draft.copy(status = it) }
                OutlinedTextField(draft.plan, { draft = draft.copy(plan = it) },
                    label = { Text("Kilder og søgeplan") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                OutlinedTextField(draft.result, { draft = draft.copy(result = it) },
                    label = { Text("Fund, negative søgninger og næste skridt") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                OutlinedButton(onClick = { copyPrompt = true }, enabled = draft.question.isNotBlank()) {
                    Text("Kopiér forskningsbrief")
                }
                if (copied) Text("Brief kopieret", color = MaterialTheme.colorScheme.secondary)
                if (onDelete != null) TextButton(onClick = { deletePrompt = true }) {
                    Text("Slet opgave", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft.copy(question = draft.question.trim())) },
                enabled = draft.question.isNotBlank()) { Text("Gem") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuller") } }
    )
    if (copyPrompt) AlertDialog(
        onDismissRequest = { copyPrompt = false },
        title = { Text("Kopiér brief?") },
        text = { Text("Briefen kan indeholde personoplysninger og dine forskningsnoter. Intet sendes fra Ophav. Gennemgå teksten, før du deler den med en ekstern tjeneste.") },
        confirmButton = { TextButton(onClick = {
            clipboard.setText(AnnotatedString(researchBrief(draft, people.find { it.id == draft.personId })))
            copied = true
            copyPrompt = false
        }) { Text("Kopiér") } },
        dismissButton = { TextButton(onClick = { copyPrompt = false }) { Text("Annuller") } }
    )
    if (deletePrompt && onDelete != null) AlertDialog(
        onDismissRequest = { deletePrompt = false },
        title = { Text("Slet forskningsopgave?") },
        text = { Text("Opgaven og dens noter fjernes. Personer og registrerede kilder påvirkes ikke.") },
        confirmButton = { TextButton(onClick = onDelete) { Text("Slet") } },
        dismissButton = { TextButton(onClick = { deletePrompt = false }) { Text("Annuller") } }
    )
}

@Composable
fun ResearchOption(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text("$label: $selected") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(option) }, onClick = {
                    onSelect(option)
                    expanded = false
                })
            }
        }
    }
}
