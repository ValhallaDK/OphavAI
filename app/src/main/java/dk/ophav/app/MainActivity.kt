package dk.ophav.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity: ComponentActivity() {
 override fun onCreate(savedInstanceState:Bundle?) {
 super.onCreate(savedInstanceState)
 val prefs=getSharedPreferences("ophav",MODE_PRIVATE)
 val initial=runCatching { readPeople(prefs.getString("people","[]").orEmpty()) }.getOrDefault(emptyList())
 setContent {
 MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xFFECC46C),onPrimary=Color(0xFF142A19),secondary=Color(0xFFA8CCAA),background=Color(0xFF0C1C16),surface=Color(0xFF172920),onBackground=Color(0xFFF0EDE2),onSurface=Color(0xFFF0EDE2))) {
 var people by remember { mutableStateOf(initial) }
 var sources by remember { mutableStateOf(readSources(prefs.getString("sources","[]").orEmpty())) }
 var tasks by remember { mutableStateOf(runCatching { readTasks(prefs.getString("tasks","[]").orEmpty()) }.getOrDefault(emptyList())) }
 var taskEdit by remember { mutableStateOf<ResearchTask?>(null) }
 var taskFilter by remember { mutableStateOf("Aktive") }
 var researchPersonId by rememberSaveable { mutableStateOf("") }
 var aiOpen by rememberSaveable { mutableStateOf(false) }
 var aiEndpoint by remember { mutableStateOf(prefs.getString("aiEndpoint","").orEmpty()) }
 var aiToken by remember { mutableStateOf("") }
 fun saveTasks(next: List<ResearchTask>) {
     tasks = next
     prefs.edit().putString("tasks", writeTasks(next)).apply()
 }
 fun updateTask(updated: ResearchTask) {
     saveTasks(if (tasks.any { it.id == updated.id }) tasks.map { if (it.id == updated.id) updated else it } else tasks + updated)
 }
 if (aiOpen) {
     ConnectedChatGptResearchDialog(
         person = people.find { it.id == researchPersonId },
         endpoint = aiEndpoint,
         token = aiToken,
         onConnection = { endpoint, token ->
             aiEndpoint = endpoint
             aiToken = token
             prefs.edit().putString("aiEndpoint", endpoint).apply()
         },
         onDismiss = { aiOpen = false },
         onSave = { task ->
             updateTask(task)
             taskFilter = "Aktive"
             aiOpen = false
         }
     )
 }
 taskEdit?.let { task ->
     val persisted = tasks.any { it.id == task.id }
     ResearchTaskDialog(task, people,
         onDismiss = { taskEdit = null },
         onSave = { updated -> updateTask(updated); taskEdit = null },
         onDelete = if (persisted) { { saveTasks(tasks.filterNot { it.id == task.id }); taskEdit = null } } else null)
 }
 var timelineId by remember { mutableStateOf<String?>(null) }
 timelineId?.let { id -> people.find{it.id==id}?.let { p -> AlertDialog(onDismissRequest={timelineId=null},title={Text("Livshistorie · "+p.name)},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){ listOf(Triple("Fødsel",p.born,p.place),Triple("Erhverv","",p.occupation),Triple("Død",p.died,p.deathPlace)).filter{it.second.isNotBlank()||it.third.isNotBlank()}.forEach{(label,date,detail)->Text(label,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary);Text(listOf(date,detail).filter{it.isNotBlank()}.joinToString(" · "))};Text("Dokumentation",style=MaterialTheme.typography.titleMedium);sources.filter{it.personId==id}.forEach{s->Text(s.title+" · "+s.status);Text(s.reference)};if(p.notes.isNotBlank()){Text("Forskningsnoter");Text(p.notes)}}},confirmButton={TextButton(onClick={timelineId=null}){Text("Luk")}}) } }
 var sourceEdit by remember { mutableStateOf<ResearchSource?>(null) }
 fun saveSources(next:List<ResearchSource>){sources=next;prefs.edit().putString("sources",writeSources(next)).apply()}
 sourceEdit?.let { s -> SourceDialog(s,people,onDismiss={sourceEdit=null},onSave={ updated -> saveSources(sources.filter{it.id!=updated.id}+updated);sourceEdit=null }) }
 var tab by rememberSaveable { mutableStateOf("Hjem") }
 var focusId by remember { mutableStateOf("") }
 var query by remember { mutableStateOf("") }
 var edit by remember { mutableStateOf<Int?>(null) }
 fun save(next:List<Person>) {
     people=next
     prefs.edit().putString("people",writePeople(next)).apply()
 }
 val context=LocalContext.current
 var transferMessage by remember { mutableStateOf("") }
 var pendingImport by remember { mutableStateOf<List<Person>?>(null) }
 var pendingBackup by remember { mutableStateOf<OphavBackup?>(null) }
 var backupNotice by remember { mutableStateOf(false) }
 val backupImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
     if (uri != null) runCatching {
         val raw = requireNotNull(context.contentResolver.openInputStream(uri)).use {
             it.readNBytesCompat(OphavBackup.MAX_BYTES)
         }.toString(Charsets.UTF_8)
         OphavBackup.decode(raw)
     }.onSuccess { pendingBackup = it }
         .onFailure { transferMessage = "Gendannelse mislykkedes: " + it.message }
 }
 val backupExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
     if (uri != null) runCatching {
         val bytes = OphavBackup(people, sources, tasks).encode().toByteArray(Charsets.UTF_8)
         require(bytes.size <= OphavBackup.MAX_BYTES) { "Sikkerhedskopien overskrider 10 MB" }
         requireNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(bytes) }
     }.onSuccess { transferMessage = "Sikkerhedskopi gemt" }
         .onFailure { transferMessage = "Sikkerhedskopi mislykkedes: " + it.message }
 }
 if (backupNotice) AlertDialog(
     onDismissRequest = { backupNotice = false },
     title = { Text("Gem sikkerhedskopi") },
     text = { Text("Kopien indeholder alle personer, kilder og forskningsopgaver. Den er ikke krypteret og kan indeholde private oplysninger. Gem den et sikkert sted.") },
     confirmButton = { TextButton(onClick = { backupNotice = false; backupExporter.launch("Ophav-sikkerhedskopi.json") }) { Text("Vælg placering") } },
     dismissButton = { TextButton(onClick = { backupNotice = false }) { Text("Annuller") } }
 )
 pendingBackup?.let { backup ->
     AlertDialog(
         onDismissRequest = { pendingBackup = null },
         title = { Text("Erstat dit lokale arkiv?") },
         text = { Text("Sikkerhedskopien indeholder ${backup.people.size} personer, ${backup.sources.size} kilder og ${backup.tasks.size} forskningsopgaver. Alle nuværende data bliver erstattet, ikke flettet sammen. Gem en sikkerhedskopi af dit nuværende arkiv først, hvis du vil bevare det.") },
         confirmButton = { TextButton(onClick = {
             val saved = runCatching {
                 prefs.edit().putString("people", writePeople(backup.people))
                     .putString("sources", writeSources(backup.sources))
                     .putString("tasks", writeTasks(backup.tasks)).commit()
             }.getOrDefault(false)
             if (saved) {
                 people = backup.people
                 sources = backup.sources
                 tasks = backup.tasks
                 focusId = ""
                 researchPersonId = ""
                 transferMessage = "Arkivet er gendannet"
             } else transferMessage = "Kunne ikke gemme gendannelsen"
             pendingBackup = null
         }) { Text("Erstat arkiv") } },
         dismissButton = { TextButton(onClick = { pendingBackup = null }) { Text("Annuller") } }
     )
 }
 val importer=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
 if(uri!=null)runCatching{
 val bytes=context.contentResolver.openInputStream(uri)!!.use{it.readNBytesCompat(10*1024*1024)}
 Gedcom.decode(bytes.toString(Charsets.UTF_8))
 }.onSuccess{pendingImport=it}.onFailure{transferMessage="Import mislykkedes: "+it.message}
 }
 val exporter=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->
 if(uri!=null)runCatching{context.contentResolver.openOutputStream(uri)!!.use{it.write(Gedcom.encode(people).toByteArray(Charsets.UTF_8))}}.onSuccess{transferMessage="GEDCOM gemt"}.onFailure{transferMessage="Eksport mislykkedes: "+it.message}
 }
 pendingImport?.let{incoming->AlertDialog(onDismissRequest={pendingImport=null},title={Text("Importér stamtræ?")},text={Text("${incoming.size} personer tilføjes. Eksisterende personer beholdes. Navn, fødsel, død, erhverv, noter og forældre importeres. Dubletter sammenlægges ikke.")},confirmButton={TextButton(onClick={save(people+incoming);pendingImport=null;transferMessage="Import gennemført"}){Text("Importér")}},dismissButton={TextButton(onClick={pendingImport=null}){Text("Annuller")}})}
 Scaffold(bottomBar={ NavigationBar { listOf("Hjem","Personer","Slægt","Forskning","Kilder").forEach { t -> NavigationBarItem(selected=tab==t,onClick={tab=t},icon={Text(when(t){"Hjem"->"⌂";"Personer"->"♧";"Slægt"->"♧";"Forskning"->"✦";else->"▤"},fontSize=22.sp)},label={Text(t)}) } } }) { padding ->
 LazyColumn(Modifier.fillMaxSize().padding(padding).padding(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
 item {
     Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
         Image(painterResource(R.drawable.ophav_logo), contentDescription = "Ophav – slægtstræ med rødder",
             modifier = Modifier.size(66.dp).clip(RoundedCornerShape(14.dp)))
         Column {
             Text("O P H A V",style=MaterialTheme.typography.headlineLarge,color=MaterialTheme.colorScheme.primary)
             Text("Din historie begynder før dig.",color=MaterialTheme.colorScheme.secondary,style=MaterialTheme.typography.bodyMedium)
         }
     }
 }
 when(tab) {
 "Hjem" -> { item { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(24.dp)) { Text("Dit slægtsunivers",style=MaterialTheme.typography.headlineSmall); Text("${people.size} personer · ${sources.size} kilder · ${tasks.count{it.status != "Afsluttet"}} aktive opgaver"); Spacer(Modifier.height(12.dp)); Button(onClick={edit=-1}){Text("Tilføj en person")} } } }; item { Text("GEDCOM",style=MaterialTheme.typography.titleLarge); Text("Foreløbig import og eksport af grunddata."); OutlinedButton(onClick={importer.launch(arrayOf("*/*"))}){Text("Importér GEDCOM")}; OutlinedButton(onClick={exporter.launch("Ophav.ged")},enabled=people.isNotEmpty()){Text("Eksportér GEDCOM")}; Text("Sikkerhedskopi",style=MaterialTheme.typography.titleLarge); Text("Bevar hele Ophav-arkivet med personer, kilder og forskningsopgaver."); OutlinedButton(onClick={backupNotice=true}){Text("Gem sikkerhedskopi")}; OutlinedButton(onClick={backupImporter.launch(arrayOf("application/json","application/octet-stream","text/plain"))}){Text("Gendan sikkerhedskopi")}; if(transferMessage.isNotBlank()) Text(transferMessage); Text("Senest tilføjede personer",style=MaterialTheme.typography.titleLarge) }; items(people.takeLast(5).reversed()){p-> OutlinedButton(onClick={edit=people.indexOf(p)},modifier=Modifier.fillMaxWidth()){Text(p.name)} } }
 "Personer" -> { item { OutlinedTextField(query,{query=it},label={Text("Søg efter navn eller sted")},modifier=Modifier.fillMaxWidth()); Button(onClick={edit=-1}){Text("Ny person")} }; items(people.indices.filter { people[it].name.contains(query,true)||people[it].place.contains(query,true) }){i-> val p=people[i]; Card(onClick={edit=i},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(18.dp)){Text(p.name,style=MaterialTheme.typography.titleLarge); Text(listOf(p.born,p.place,p.died.takeIf{it.isNotBlank()}?.let{"Død: "+it}.orEmpty(),p.occupation).filter{it.isNotBlank()}.joinToString(" · "));Row { TextButton(onClick={timelineId=p.id}){Text("Livshistorie")}; TextButton(onClick={researchPersonId=p.id; taskFilter="Aktive"; tab="Forskning"}){Text("Forskning")} }}} } }
 "Slægt" -> { item { Text("Familierelationer",style=MaterialTheme.typography.headlineSmall); Text("Vælg en person for at se anerne."); if(people.isNotEmpty()){ ParentPicker("Hovedperson",focusId.ifBlank{people.first().id},people){focusId=it}; AncestorTree(people.find{it.id==focusId}?:people.first(),people){p->edit=people.indexOf(p)} } }; items(people.indices.toList()){i-> val p=people[i]; Card(onClick={edit=i},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(18.dp)){Text(p.name,style=MaterialTheme.typography.titleLarge); Text("Far: "+(people.find{it.id==p.father}?.name?:"Ukendt")); Text("Mor: "+(people.find{it.id==p.mother}?.name?:"Ukendt")); Text("Kilder: "+sources.count{it.personId==p.id}); Text("Børn: "+people.filter{it.father==p.id||it.mother==p.id}.joinToString{it.name}.ifBlank{"Ingen registreret"})}} } }
 "Forskning" -> {
     item {
         Text("Forskningsværksted",style=MaterialTheme.typography.headlineSmall)
         Text("${tasks.count { it.status == "Åben" }} åbne · ${tasks.count { it.status == "I gang" }} i gang · ${tasks.count { it.status == "Afsluttet" }} afsluttede")
         Text("Planlæg undersøgelser og registrér det du finder. Opgaverne ændrer ikke automatisk stamtræet.")
         Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),modifier=Modifier.fillMaxWidth()) {
             Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                 Text("Ophav AI",style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.primary)
                 Text("Log ind med din ChatGPT-konto, vælg AI-model, og undersøg din slægt direkte i Ophav.")
                 Text("Privat beta · ChatGPT-login · ingen serveradresse",style=MaterialTheme.typography.labelMedium)
                 Button(onClick={aiOpen=true},modifier=Modifier.fillMaxWidth()){Text("Start AI-undersøgelse")}
             }
         }
         Button(onClick={taskEdit=ResearchTask(personId=researchPersonId)}){Text("Ny forskningsopgave")}
         ResearchOption("Vis", listOf("Aktive", "Alle", "Afsluttede"), taskFilter) { taskFilter = it }
         ParentPicker("Afgræns til person",researchPersonId,people,emptyLabel="Alle personer"){researchPersonId=it}
     }
     val visibleTasks = sortedTasks(tasks).filter { task ->
         (researchPersonId.isBlank() || task.personId == researchPersonId) &&
         when(taskFilter) {
             "Aktive" -> task.status != "Afsluttet"
             "Afsluttede" -> task.status == "Afsluttet"
             else -> true
         }
     }
     if (visibleTasks.isEmpty()) item { Text("Ingen opgaver i dette udvalg.") }
     items(visibleTasks, key = { it.id }) { task ->
         ResearchTaskCard(task, people.find { it.id == task.personId },
             onEdit = { taskEdit = task }, onStatus = { status -> updateTask(task.copy(status = status)) })
     }
     people.find { it.id == researchPersonId }?.let { selected ->
         val suggestions = suggestedTasks(selected).filter { suggestion ->
             tasks.none { it.personId == selected.id && it.question.equals(suggestion.question, ignoreCase = true) }
         }
         if (suggestions.isNotEmpty()) item { Text("Forslag til undersøgelser", style=MaterialTheme.typography.titleLarge) }
         items(suggestions, key = { "suggestion:" + it.question }) { suggestion ->
             OutlinedCard(Modifier.fillMaxWidth()) {
                 Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                     Text(suggestion.question, style = MaterialTheme.typography.titleMedium)
                     Text(suggestion.plan)
                     TextButton(onClick = { taskEdit = suggestion }) { Text("Opret opgave") }
                 }
             }
         }
     }
     val personNotes = people.filter { it.notes.isNotBlank() && (researchPersonId.isBlank() || it.id == researchPersonId) }
     if (personNotes.isNotEmpty()) {
         item { Text("Personernes forskningsnoter",style=MaterialTheme.typography.titleLarge) }
         items(personNotes, key = { "note:" + it.id }) { p ->
             Card(onClick={edit=people.indexOf(p)},modifier=Modifier.fillMaxWidth()) {
                 Column(Modifier.padding(16.dp)) { Text(p.name,style=MaterialTheme.typography.titleMedium);Text(p.notes) }
             }
         }
     }

 }
 else -> { item { ArchiveDirectory() }; item { Text("Kildearkiv",style=MaterialTheme.typography.headlineSmall); Text("Registrér dokumentation og knyt den til en person."); Button(onClick={sourceEdit=ResearchSource()}){Text("Tilføj kilde")} }; items(sources){s->Card(onClick={sourceEdit=s},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text(s.title,style=MaterialTheme.typography.titleLarge);Text(s.archive+" · "+s.reference);Text(people.find{it.id==s.personId}?.name?:"Ingen person tilknyttet");Text(s.status);if(s.notes.isNotBlank())Text(s.notes)}}} }
 }
 }
 }
 edit?.let { index ->
 val old=people.getOrNull(index)
 var name by remember(index){mutableStateOf(old?.name.orEmpty())}
 var born by remember(index){mutableStateOf(old?.born.orEmpty())}
 var place by remember(index){mutableStateOf(old?.place.orEmpty())}
 var notes by remember(index){mutableStateOf(old?.notes.orEmpty())}
 var died by remember(index){mutableStateOf(old?.died.orEmpty())}
 var occupation by remember(index){mutableStateOf(old?.occupation.orEmpty())}
 var deathPlace by remember(index){mutableStateOf(old?.deathPlace.orEmpty())}
 var father by remember(index){mutableStateOf(old?.father.orEmpty())}
 var mother by remember(index){mutableStateOf(old?.mother.orEmpty())}
 val eligible=people.filter { candidate -> candidate.id!=old?.id && !hasAncestor(candidate.id,old?.id,people) }
 AlertDialog(onDismissRequest={edit=null},title={Text(if(index<0)"Ny person" else "Rediger person")},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(name,{name=it},label={Text("Fulde navn")});OutlinedTextField(born,{born=it},label={Text("Fødselsdato")});OutlinedTextField(place,{place=it},label={Text("Fødested")});OutlinedTextField(died,{died=it},label={Text("Dødsdato")});OutlinedTextField(deathPlace,{deathPlace=it},label={Text("Dødssted")});OutlinedTextField(occupation,{occupation=it},label={Text("Erhverv")});OutlinedTextField(notes,{notes=it},label={Text("Noter og forskningsspor")}); ParentPicker("Far",father,eligible.filter{it.id!=mother}){father=it}; ParentPicker("Mor",mother,eligible.filter{it.id!=father}){mother=it}}},confirmButton={TextButton(enabled=name.isNotBlank(),onClick={val p=Person(name.trim(),born,place,notes,old?.id?:java.util.UUID.randomUUID().toString(),father,mother,died,occupation,deathPlace);save(if(index<0)people+p else people.toMutableList().apply{set(index,p)});edit=null}){Text("Gem")}},dismissButton={TextButton(onClick={edit=null}){Text("Annuller")}})
 }
 }
 }
 }
}

@Composable fun ParentPicker(label:String,selected:String,people:List<Person>,emptyLabel:String="Ukendt",onSelect:(String)->Unit){
 var expanded by remember{mutableStateOf(false)}
 Box {
 OutlinedButton(onClick={expanded=true}){Text(label+": "+(people.find{it.id==selected}?.name?:emptyLabel))}
 DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
 DropdownMenuItem(text={Text(emptyLabel)},onClick={onSelect("");expanded=false})
 people.forEach{p->DropdownMenuItem(text={Text(p.name)},onClick={onSelect(p.id);expanded=false})}
 }
 }
}

@Composable fun AncestorTree(root:Person,people:List<Person>,onPerson:(Person)->Unit){
 val byId=people.associateBy{it.id}
 var depth by remember { mutableStateOf(3) }
 Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
 OutlinedButton(onClick={depth=(depth-1).coerceAtLeast(2)}){Text("−")}
 Text("$depth generationer",modifier=Modifier.padding(top=12.dp))
 OutlinedButton(onClick={depth=(depth+1).coerceAtMost(5)}){Text("+")}
 }
 Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp),horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally){
 var generation:List<Person?> = listOf(root)
 repeat(depth){level->
 if(level>0) Text("│",color=MaterialTheme.colorScheme.secondary)
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
 generation.forEach{p->
 Card(onClick={if(p!=null)onPerson(p)},modifier=Modifier.width(136.dp),enabled=p!=null){
 Column(Modifier.padding(12.dp)){
 Text(p?.name?:"Ukendt",style=MaterialTheme.typography.titleSmall)
 Text(p?.born.orEmpty(),style=MaterialTheme.typography.bodySmall)
 }
 }
 }
 }
 generation=generation.flatMap{p->listOf(byId[p?.father],byId[p?.mother])}
 }
 }
 }
}

private fun java.io.InputStream.readNBytesCompat(limit:Int):ByteArray {
 val out=java.io.ByteArrayOutputStream()
 val buffer=ByteArray(8192)
 while(true){val n=read(buffer);if(n<0)break;require(out.size()+n<=limit){"Filen er for stor (maks. 10 MB)"};out.write(buffer,0,n)}
 return out.toByteArray()
}


