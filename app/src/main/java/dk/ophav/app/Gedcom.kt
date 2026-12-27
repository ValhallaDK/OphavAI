package dk.ophav.app

object Gedcom {
 fun decode(text:String):List<Person>{
  val records=mutableListOf<MutableList<String>>()
  text.removePrefix("\uFEFF").lineSequence().forEach { raw ->
   val line=raw.trim()
   if(line.startsWith("0 ")) records.add(mutableListOf(line))
   else records.lastOrNull()?.add(line)
  }
  val ids=mutableMapOf<String,String>()
  val persons=mutableListOf<Person>()
  for(r in records){
   val head=r.first().split(Regex("\\s+"))
   if(head.size<3||head[2]!="INDI")continue
   require(head[1] !in ids){"Dublet i GEDCOM"}
   val id=java.util.UUID.randomUUID().toString()
   ids[head[1]]=id
   var name="";var born="";var place="";var notes="";var event="";var died="";var deathPlace="";var occupation=""
   for(line in r.drop(1)){
    val parts=line.split(" ",limit=3)
    if(parts.size<2)continue
    val value=parts.getOrElse(2){""}
    if(parts[0]=="1"){
     event=parts[1]
     if(event=="NAME")name=value.replace("/","").trim()
     if(event=="OCCU")occupation=value
     if(event=="NOTE")notes+=value+"\n"
    }else if(parts[0]=="2"&&event=="BIRT"){
     if(parts[1]=="DATE")born=value
     if(parts[1]=="PLAC")place=value
    }else if(parts[0]=="2"&&event=="DEAT"){
     if(parts[1]=="DATE")died=value
     if(parts[1]=="PLAC")deathPlace=value
    }
   }
   persons.add(Person(name.ifBlank{"Ukendt"},born,place,notes.trim(),id,died=died,occupation=occupation,deathPlace=deathPlace))
  }
  val links=mutableMapOf<String,Pair<String,String>>()
  for(r in records){
   if(!r.first().endsWith(" FAM"))continue
   val father=ids[r.firstOrNull{it.startsWith("1 HUSB ")}?.substringAfter("1 HUSB ")].orEmpty()
   val mother=ids[r.firstOrNull{it.startsWith("1 WIFE ")}?.substringAfter("1 WIFE ")].orEmpty()
   for(line in r.filter{it.startsWith("1 CHIL ")}){
    val child=ids[line.substringAfter("1 CHIL ")]?:continue
    require(child!=father&&child!=mother){"Ugyldig familierelation"}
    if(child !in links)links[child]=father to mother
   }
  }
  val result=persons.map{p->links[p.id]?.let{p.copy(father=it.first,mother=it.second)}?:p}
  require(result.isNotEmpty()){"Ingen personer fundet"}
  for(p in result)require(!hasAncestor(p.father,p.id,result)&&!hasAncestor(p.mother,p.id,result)){"Cirkulær familierelation"}
  return result
 }
 fun encode(people:List<Person>):String=buildString{
  val ids=people.mapIndexed{i,p->p.id to "@I"+(i+1)+"@"}.toMap()
  fun clean(s:String)=s.replace("\r"," ").replace("\n"," ").replace("@","@@")
  appendLine("0 HEAD");appendLine("1 SOUR OPHAV");appendLine("1 GEDC");appendLine("2 VERS 5.5.1");appendLine("2 FORM LINEAGE-LINKED");appendLine("1 CHAR UTF-8")
  val families=people.filter{it.father in ids||it.mother in ids}.groupBy{it.father to it.mother}.entries.toList()
  for(p in people){
   appendLine("0 "+ids[p.id]+" INDI");appendLine("1 NAME "+clean(p.name))
   if(p.born.isNotBlank()||p.place.isNotBlank()){appendLine("1 BIRT");if(p.born.isNotBlank())appendLine("2 DATE "+clean(p.born));if(p.place.isNotBlank())appendLine("2 PLAC "+clean(p.place))}
   if(p.died.isNotBlank()||p.deathPlace.isNotBlank()){appendLine("1 DEAT");if(p.died.isNotBlank())appendLine("2 DATE "+clean(p.died));if(p.deathPlace.isNotBlank())appendLine("2 PLAC "+clean(p.deathPlace))}
   if(p.occupation.isNotBlank())appendLine("1 OCCU "+clean(p.occupation))
   if(p.notes.isNotBlank())appendLine("1 NOTE "+clean(p.notes))
   families.forEachIndexed{i,f->if(p in f.value)appendLine("1 FAMC @F"+(i+1)+"@");if(p.id==f.key.first||p.id==f.key.second)appendLine("1 FAMS @F"+(i+1)+"@")}
  }
  families.forEachIndexed{i,f->
   appendLine("0 @F"+(i+1)+"@ FAM")
   ids[f.key.first]?.let{appendLine("1 HUSB "+it)}
   ids[f.key.second]?.let{appendLine("1 WIFE "+it)}
   f.value.forEach{appendLine("1 CHIL "+ids[it.id])}
  }
  appendLine("0 TRLR")
 }
}
