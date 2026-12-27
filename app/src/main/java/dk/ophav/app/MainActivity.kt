package dk.ophav.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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

data class Person(val name:String,val born:String,val place:String,val notes:String)
class MainActivity: ComponentActivity() {
 override fun onCreate(savedInstanceState:Bundle?) {
 super.onCreate(savedInstanceState)
 val prefs=getSharedPreferences("ophav",MODE_PRIVATE)
 val initial=runCatching { val a=JSONArray(prefs.getString("people","[]")); List(a.length()){i-> val p=a.getJSONObject(i); Person(p.getString("name"),p.optString("born"),p.optString("place"),p.optString("notes")) } }.getOrDefault(emptyList())
 setContent {
 MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xFFE6B77D),secondary=Color(0xFF72CFC1),background=Color(0xFF0B1420),surface=Color(0xFF152333))) {
 var people by remember { mutableStateOf(initial) }
 var tab by remember { mutableStateOf("Hjem") }
 var query by remember { mutableStateOf("") }
 var edit by remember { mutableStateOf<Int?>(null) }
 fun save(next:List<Person>) { people=next; val a=JSONArray(); next.forEach { a.put(JSONObject().put("name",it.name).put("born",it.born).put("place",it.place).put("notes",it.notes)) }; prefs.edit().putString("people",a.toString()).apply() }
 Scaffold(bottomBar={ NavigationBar { listOf("Hjem","Personer","Forskning","Kilder").forEach { t -> NavigationBarItem(selected=tab==t,onClick={tab=t},icon={Text(when(t){"Hjem"->"⌂";"Personer"->"♧";"Forskning"->"✦";else->"▤"},fontSize=22.sp)},label={Text(t)}) } } }) { padding ->
 LazyColumn(Modifier.fillMaxSize().padding(padding).padding(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
 item { Text("O P H A V",style=MaterialTheme.typography.headlineLarge,color=MaterialTheme.colorScheme.primary); Text("Din historie begynder før dig.",color=MaterialTheme.colorScheme.secondary) }
 when(tab) {
 "Hjem" -> { item { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(24.dp)) { Text("Dit slægtsunivers",style=MaterialTheme.typography.headlineSmall); Text("${people.size} personer i dit arkiv"); Spacer(Modifier.height(12.dp)); Button(onClick={edit=-1}){Text("Tilføj en person")} } } }; item { Text("Fortsæt din forskning",style=MaterialTheme.typography.titleLarge) }; items(people.takeLast(5).reversed()){p-> OutlinedButton(onClick={edit=people.indexOf(p)},modifier=Modifier.fillMaxWidth()){Text(p.name)} } }
 "Personer" -> { item { OutlinedTextField(query,{query=it},label={Text("Søg efter navn eller sted")},modifier=Modifier.fillMaxWidth()); Button(onClick={edit=-1}){Text("Ny person")} }; items(people.indices.filter { people[it].name.contains(query,true)||people[it].place.contains(query,true) }){i-> val p=people[i]; Card(onClick={edit=i},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(18.dp)){Text(p.name,style=MaterialTheme.typography.titleLarge); Text(listOf(p.born,p.place).filter{it.isNotBlank()}.joinToString(" · "))}} } }
 "Forskning" -> { item { Text("Forskningsværksted",style=MaterialTheme.typography.headlineSmall); Text("AI-forskning er endnu ikke tilsluttet. Gem foreløbige spor og spørgsmål i personens noter.") }; items(people.filter{it.notes.isNotBlank()}){p->Card{Column(Modifier.padding(16.dp)){Text(p.name);Text(p.notes)}}} }
 else -> { item { Text("Kildearkiv",style=MaterialTheme.typography.headlineSmall); Text("Kilderegistrering kommer i en senere version. Notér arkiv, opslag og dato i personens noter indtil da.") } }
 }
 }
 }
 edit?.let { index ->
 val old=people.getOrNull(index)
 var name by remember(index){mutableStateOf(old?.name.orEmpty())}
 var born by remember(index){mutableStateOf(old?.born.orEmpty())}
 var place by remember(index){mutableStateOf(old?.place.orEmpty())}
 var notes by remember(index){mutableStateOf(old?.notes.orEmpty())}
 AlertDialog(onDismissRequest={edit=null},title={Text(if(index<0)"Ny person" else "Rediger person")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(name,{name=it},label={Text("Fulde navn")});OutlinedTextField(born,{born=it},label={Text("Fødselsdato")});OutlinedTextField(place,{place=it},label={Text("Fødested")});OutlinedTextField(notes,{notes=it},label={Text("Noter og forskningsspor")})}},confirmButton={TextButton(enabled=name.isNotBlank(),onClick={val p=Person(name.trim(),born,place,notes);save(if(index<0)people+p else people.toMutableList().apply{set(index,p)});edit=null}){Text("Gem")}},dismissButton={TextButton(onClick={edit=null}){Text("Annuller")}})
 }
 }
 }
 }
}
