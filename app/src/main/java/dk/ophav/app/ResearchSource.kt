package dk.ophav.app
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

data class ResearchSource(val id:String=java.util.UUID.randomUUID().toString(),val title:String="",val archive:String="",val reference:String="",val url:String="",val personId:String="",val notes:String="",val status:String="Ubekræftet spor")
internal fun decodeSources(a: JSONArray): List<ResearchSource> =
 List(a.length()){i->val o=a.getJSONObject(i);ResearchSource(o.getString("id"),o.optString("title"),o.optString("archive"),o.optString("reference"),o.optString("url"),o.optString("personId"),o.optString("notes"),o.optString("status","Ubekræftet spor"))}
fun readSources(raw:String):List<ResearchSource> = runCatching { decodeSources(JSONArray(raw)) }.getOrDefault(emptyList())
fun writeSources(sources:List<ResearchSource>):String {
 val a=JSONArray()
 sources.forEach{s->a.put(JSONObject().put("id",s.id).put("title",s.title).put("archive",s.archive).put("reference",s.reference).put("url",s.url).put("personId",s.personId).put("notes",s.notes).put("status",s.status))}
 return a.toString()
}
@Composable fun SourceDialog(source:ResearchSource,people:List<Person>,onDismiss:()->Unit,onSave:(ResearchSource)->Unit){
 var draft by remember(source.id){mutableStateOf(source)}
 AlertDialog(onDismissRequest=onDismiss,title={Text("Kildeoplysninger")},text={
 Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
 OutlinedTextField(draft.title,{draft=draft.copy(title=it)},label={Text("Kildens titel")})
 OutlinedTextField(draft.archive,{draft=draft.copy(archive=it)},label={Text("Arkiv eller samling")})
 OutlinedTextField(draft.reference,{draft=draft.copy(reference=it)},label={Text("Årgang, opslag, side")})
 OutlinedTextField(draft.url,{draft=draft.copy(url=it)},label={Text("Link til originalkilde")})
 ParentPicker("Person",draft.personId,people){draft=draft.copy(personId=it)}
 Text("Forskningsstatus")
 listOf("Ubekræftet spor","Hypotese","Dokumenteret fund").forEach{status->
 Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){RadioButton(selected=draft.status==status,onClick={draft=draft.copy(status=status)});Text(status)}
 }
 OutlinedTextField(draft.notes,{draft=draft.copy(notes=it)},label={Text("Transskription og noter")})
 }
 },confirmButton={TextButton(enabled=draft.title.isNotBlank(),onClick={onSave(draft)}){Text("Gem")}},dismissButton={TextButton(onClick=onDismiss){Text("Annuller")}})
}

