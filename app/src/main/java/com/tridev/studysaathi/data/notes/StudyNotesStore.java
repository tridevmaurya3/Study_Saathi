package com.tridev.studysaathi.data.notes;
import android.content.*;
import org.json.*;
import java.util.*;

public final class StudyNotesStore {
 public static final String LEGACY="study_saathi_chapter_notes_v1", STORE="study_saathi_notes_v2";
 private final SharedPreferences prefs,old;
 public StudyNotesStore(Context c){prefs=c.getSharedPreferences(STORE,0);old=c.getSharedPreferences(LEGACY,0);}
 public static final class Note {
  public String id=UUID.randomUUID().toString(),title="",content="",subject="",chapter="",legacy="",type="Text Note",category="Important Points",priority="Normal",paper="Plain",color="Blue",repeat="Once";
  public long profile,subjectId,bookId,chapterId,updated,reminder;public int before,snooze=5;public boolean pinned,archived,deleted,completed;
  public JSONArray files=new JSONArray();
  public JSONObject json(){JSONObject j=new JSONObject();try{
   j.put("id",id).put("title",title).put("content",content).put("subject",subject).put("chapter",chapter).put("legacy",legacy).put("type",type).put("category",category).put("priority",priority).put("paper",paper).put("color",color).put("repeat",repeat)
   .put("profile",profile).put("subjectId",subjectId).put("bookId",bookId).put("chapterId",chapterId).put("updated",updated).put("reminder",reminder).put("before",before).put("snooze",snooze).put("pinned",pinned).put("archived",archived).put("deleted",deleted).put("completed",completed).put("files",files);
  }catch(JSONException e){throw new IllegalStateException(e);}return j;}
  public static Note read(String s)throws JSONException{JSONObject j=new JSONObject(s);Note n=new Note();n.id=j.getString("id");n.title=j.optString("title");n.content=j.optString("content");n.subject=j.optString("subject");n.chapter=j.optString("chapter");n.legacy=j.optString("legacy");n.type=j.optString("type","Text Note");n.category=j.optString("category","Important Points");n.priority=j.optString("priority","Normal");n.paper=j.optString("paper","Plain");n.color=j.optString("color","Blue");n.repeat=j.optString("repeat","Once");
   n.profile=j.getLong("profile");n.subjectId=j.optLong("subjectId");n.bookId=j.optLong("bookId");n.chapterId=j.optLong("chapterId");n.updated=j.optLong("updated");n.reminder=j.optLong("reminder");n.before=j.optInt("before");n.snooze=j.optInt("snooze",5);n.pinned=j.optBoolean("pinned");n.archived=j.optBoolean("archived");n.deleted=j.optBoolean("deleted");n.completed=j.optBoolean("completed");n.files=j.optJSONArray("files");if(n.files==null)n.files=new JSONArray();return n;}
  public Note copy(){try{return read(json().toString());}catch(JSONException e){throw new IllegalStateException(e);}}
  public boolean tracked(){return !"Text Note".equals(type);}
  public boolean done(){return "Checklist".equals(type)?StudyNoteRules.total(content)>0&&StudyNoteRules.progress(content)==100:completed;}
 }
 private String key(Note n){return n.profile+":"+n.id;}
 public boolean save(Note n){if(n.profile<=0)return false;n.updated=System.currentTimeMillis();return prefs.edit().putString(key(n),n.json().toString()).commit();}
 public List<Note> list(long profile){
  List<Note> out=new ArrayList<>();if(profile<=0)return out;Set<String> seen=new HashSet<>();
  for(Map.Entry<String,?> e:prefs.getAll().entrySet()){if(!e.getKey().startsWith(profile+":")||!(e.getValue() instanceof String))continue;try{Note n=Note.read((String)e.getValue());if(!StudyNoteRules.belongs(profile,n.profile))continue;seen.add(n.id);if(!n.deleted)out.add(n);}catch(JSONException ignored){seen.add(e.getKey().substring((profile+":").length()));}}
  for(Map.Entry<String,?> e:old.getAll().entrySet()){String key=e.getKey();if(!key.startsWith(StudyNoteRules.legacyPrefix(profile))||!(e.getValue() instanceof String))continue;
   String body=(String)e.getValue(),id=StudyNoteRules.legacyId(key);if(body.trim().isEmpty()||seen.contains(id))continue;
   Note n=new Note();n.id=id;n.profile=profile;n.legacy=key;n.content=body;String suffix=key.substring(StudyNoteRules.legacyPrefix(profile).length());int split=suffix.indexOf("_chapter_");
   n.subject=split<0?"":suffix.substring(0,split).replace('_',' ');n.chapter=split<0?suffix:suffix.substring(split+9).replace('_',' ');n.title=n.chapter.isEmpty()?"Previous note":n.chapter;
   // Do not overwrite the legacy preference; a v2 tombstone prevents reimport after removal.
   out.add(n);
  }return out;
 }
 public Note find(long profile,String id){for(Note n:list(profile))if(n.id.equals(id))return n;return null;}
}
