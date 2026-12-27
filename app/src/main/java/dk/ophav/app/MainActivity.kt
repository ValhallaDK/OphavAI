package dk.ophav.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

data class Person(val name:String,val born:String,val place:String,val notes:String,val id:String=java.util.UUID.randomUUID().toString(),val father:String="",val mother:String="",val died:String="",val occupation:String="",val deathPlace:String="")
class MainActivity: ComponentActivity() {
 override fun onCreate(savedInstanceState:Bundle?) {
 super.onCreate(savedInstanceState)
 val prefs=getSharedPreferences("ophav",MODE_PRIVATE)
 val initial=runCatching { val a=JSONArray(prefs.getString("people","[]")); List(a.length()){i-> val p=a.getJSONObject(i); Person(p.getString("name"),p.optString("born"),p.optString("place"),p.optString("notes"),p.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },p.optString("father"),p.optString("mother"),p.optString("died"),p.optString("occupation"),p.optString("deathPlace")) } }.getOrDefault(emptyList())
 setContent {
 MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xFFE6B77D),secondary=Color(0xFF72CFC1),background=Color(0xFF0B1420),surface=Color(0xFF152333))) {
 var people by remember { mutableStateOf(initial) }
 var sources by remember { mutableStateOf(readSources(prefs.getString("sources","[]").orEmpty())) }
 var timelineId by remember { mutableStateOf<String?>(null) }
 timelineId?.let { id -> people.find{it.id==id}?.let { p -> AlertDialog(onDismissRequest={timelineId=null},title={Text("Livshistorie · "+p.name)},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){ listOf(Triple("Fødsel",p.born,p.place),Triple("Erhverv","",p.occupation),Triple("Død",p.died,p.deathPlace)).filter{it.second.isNotBlank()||it.third.isNotBlank()}.forEach{(label,date,detail)->Text(label,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary);Text(listOf(date,detail).filter{it.isNotBlank()}.joinToString(" · "))};Text("Dokumentation",style=MaterialTheme.typography.titleMedium);sources.filter{it.personId==id}.forEach{s->Text(s.title+" · "+s.status);Text(s.reference)};if(p.notes.isNotBlank()){Text("Forskningsnoter");Text(p.notes)}}},confirmButton={TextButton(onClick={timelineId=null}){Text("Luk")}}) } }
 var sourceEdit by remember { mutableStateOf<ResearchSource?>(null) }
 fun saveSources(next:List<ResearchSource>){sources=next;prefs.edit().putString("sources",writeSources(next)).apply()}
 sourceEdit?.let { s -> SourceDialog(s,people,onDismiss={sourceEdit=null},onSave={ updated -> saveSources(sources.filter{it.id!=updated.id}+updated);sourceEdit=null }) }
 var tab by remember { mutableStateOf("Hjem") }
 var focusId by remember { mutableStateOf("") }
 var query by remember { mutableStateOf("") }
 var edit by remember { mutableStateOf<Int?>(null) }
 fun save(next:List<Person>) { people=next; val a=JSONArray(); next.forEach { a.put(JSONObject().put("name",it.name).put("born",it.born).put("place",it.place).put("notes",it.notes).put("id",it.id).put("father",it.father).put("mother",it.mother).put("died",it.died).put("occupation",it.occupation).put("deathPlace",it.deathPlace)) }; prefs.edit().putString("people",a.toString()).apply() }
 val context=LocalContext.current
 var transferMessage by remember { mutableStateOf("") }
 var pendingImport by remember { mutableStateOf<List<Person>?>(null) }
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
 item { Text("O P H A V",style=MaterialTheme.typography.headlineLarge,color=MaterialTheme.colorScheme.primary); Text("Din historie begynder før dig.",color=MaterialTheme.colorScheme.secondary) }
 when(tab) {
 "Hjem" -> { item { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(24.dp)) { Text("Dit slægtsunivers",style=MaterialTheme.typography.headlineSmall); Text("${people.size} personer i dit arkiv"); Spacer(Modifier.height(12.dp)); Button(onClick={edit=-1}){Text("Tilføj en person")} } } }; item { Text("GEDCOM",style=MaterialTheme.typography.titleLarge); Text("Foreløbig import og eksport af grunddata."); OutlinedButton(onClick={importer.launch(arrayOf("*/*"))}){Text("Importér GEDCOM")}; OutlinedButton(onClick={exporter.launch("Ophav.ged")},enabled=people.isNotEmpty()){Text("Eksportér GEDCOM")}; Text(transferMessage); Text("Fortsæt din forskning",style=MaterialTheme.typography.titleLarge) }; items(people.takeLast(5).reversed()){p-> OutlinedButton(onClick={edit=people.indexOf(p)},modifier=Modifier.fillMaxWidth()){Text(p.name)} } }
 "Personer" -> { item { OutlinedTextField(query,{query=it},label={Text("Søg efter navn eller sted")},modifier=Modifier.fillMaxWidth()); Button(onClick={edit=-1}){Text("Ny person")} }; items(people.indices.filter { people[it].name.contains(query,true)||people[it].place.contains(query,true) }){i-> val p=people[i]; Card(onClick={edit=i},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(18.dp)){Text(p.name,style=MaterialTheme.typography.titleLarge); Text(listOf(p.born,p.place,p.died.takeIf{it.isNotBlank()}?.let{"Død: "+it}.orEmpty(),p.occupation).filter{it.isNotBlank()}.joinToString(" · "));TextButton(onClick={timelineId=p.id}){Text("Se livshistorie →")}}} } }
 "Slægt" -> { item { Text("Familierelationer",style=MaterialTheme.typography.headlineSmall); Text("Vælg en person for at se anerne."); if(people.isNotEmpty()){ ParentPicker("Hovedperson",focusId.ifBlank{people.first().id},people){focusId=it}; AncestorTree(people.find{it.id==focusId}?:people.first(),people){p->edit=people.indexOf(p)} } }; items(people.indices.toList()){i-> val p=people[i]; Card(onClick={edit=i},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(18.dp)){Text(p.name,style=MaterialTheme.typography.titleLarge); Text("Far: "+(people.find{it.id==p.father}?.name?:"Ukendt")); Text("Mor: "+(people.find{it.id==p.mother}?.name?:"Ukendt")); Text("Kilder: "+sources.count{it.personId==p.id}); Text("Børn: "+people.filter{it.father==p.id||it.mother==p.id}.joinToString{it.name}.ifBlank{"Ingen registreret"})}} } }
 "Forskning" -> { item { Text("Forskningsværksted",style=MaterialTheme.typography.headlineSmall); Text("AI-forskning er endnu ikke tilsluttet. Gem foreløbige spor og spørgsmål i personens noter.") }; items(people.filter{it.notes.isNotBlank()}){p->Card{Column(Modifier.padding(16.dp)){Text(p.name);Text(p.notes)}}} }
 else -> { item { Text("Kildearkiv",style=MaterialTheme.typography.headlineSmall); Text("Registrér dokumentation og knyt den til en person."); Button(onClick={sourceEdit=ResearchSource()}){Text("Tilføj kilde")} }; items(sources){s->Card(onClick={sourceEdit=s},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text(s.title,style=MaterialTheme.typography.titleLarge);Text(s.archive+" · "+s.reference);Text(people.find{it.id==s.personId}?.name?:"Ingen person tilknyttet");Text(s.status);if(s.notes.isNotBlank())Text(s.notes)}}} }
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

fun hasAncestor(start:String,target:String?,people:List<Person>):Boolean {
 if(target==null)return false
 val visited=mutableSetOf<String>()
 val queue=java.util.ArrayDeque<String>()
 queue.add(start)
 while(queue.isNotEmpty()){
 val id=queue.removeFirst()
 if(id==target)return true
 if(!visited.add(id))continue
 val p=people.find{it.id==id}?:continue
 listOf(p.father,p.mother).filter{it.isNotBlank()}.forEach{queue.add(it)}
 }
 return false
}
@Composable fun ParentPicker(label:String,selected:String,people:List<Person>,onSelect:(String)->Unit){
 var expanded by remember{mutableStateOf(false)}
 Box {
 OutlinedButton(onClick={expanded=true}){Text(label+": "+(people.find{it.id==selected}?.name?:"Ukendt"))}
 DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
 DropdownMenuItem(text={Text("Ukendt")},onClick={onSelect("");expanded=false})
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
