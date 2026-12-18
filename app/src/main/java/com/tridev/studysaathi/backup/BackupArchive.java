package com.tridev.studysaathi.backup;

import android.content.Context;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Base64;
import androidx.sqlite.db.SupportSQLiteDatabase;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Stream documents separately from JSON. Archive names never become filesystem paths. */
public final class BackupArchive {
    private static final long MAX_JSON=com.tridev.studysaathi.cloud.CloudBackupLimits.MAX_RAW_BYTES;
    private static final long MAX_FILES=2L*1024*1024*1024;
    private static final int MAX_ENTRIES=20000;
    private BackupArchive(){}
    public static final class Loaded implements AutoCloseable {
        public final JSONObject data;
        final File folder;
        Loaded(JSONObject data, File folder){this.data=data;this.folder=folder;}
        public void close(){if(folder!=null){File[] files=folder.listFiles();if(files!=null)for(File f:files)f.delete();folder.delete();}}
        public int assets(){JSONArray a=data.optJSONArray("scan_assets");return a==null?0:a.length();}
    }
    public static Map<String,JSONArray> tables(JSONObject data)throws JSONException {
        Map<String,JSONArray> map=new LinkedHashMap<>();
        JSONArray ts=data.getJSONObject("database").getJSONArray("tables");
        for(int i=0;i<ts.length();i++){JSONObject t=ts.getJSONObject(i);map.put(t.getString("table_name"),t.getJSONArray("rows"));}
        return map;
    }
    public static JSONObject row(Map<String,JSONArray> tables,String table,String id)throws JSONException {
        JSONArray a=tables.get(table);if(a==null)return null;
        String key=BackupAssetPolicy.primaryKey(table);
        for(int i=0;i<a.length();i++){JSONObject r=a.getJSONObject(i);if(id.equals(r.optString(key)))return r;}return null;
    }
    /** Identity includes the ancestor chain, not just a recycled SQLite integer id. */
    public static String identity(Map<String,JSONArray> tables,String table,JSONObject row)throws JSONException {
        String col=BackupAssetPolicy.identityColumn(table);
        String v=row.optString(col,"");
        if(v.isEmpty())throw new JSONException("Missing identity: "+table);
        String parent=BackupAssetPolicy.parentTable(table);
        String suffix=table+":"+v.length()+":"+v;
        if("student_profiles".equals(table)&&row.optLong("created_at",0)<=0)
            throw new JSONException("Missing stable student creation timestamp");
        if(parent.isEmpty())return suffix;
        JSONObject p=row(tables,parent,row.optString(BackupAssetPolicy.parentColumn(table)));
        if(p==null)throw new JSONException("Missing parent: "+table);
        return identity(tables,parent,p)+"/"+suffix;
    }
    private static File safeSource(Context c,String path)throws IOException {
        if(path==null||path.isEmpty())return null;
        File f=new File(path).getCanonicalFile();
        File[] roots={c.getFilesDir(),c.getExternalFilesDir(null),c.getNoBackupFilesDir()};
        for(File root:roots)if(root!=null&&f.getPath().startsWith(root.getCanonicalPath()+File.separator)&&f.isFile())return f;
        return null;
    }
    public static boolean existing(Context c,String path)throws IOException{return safeSource(c,path)!=null;}
    private static String hex(byte[] bytes){StringBuilder b=new StringBuilder();for(byte v:bytes)b.append(String.format(Locale.US,"%02x",v&255));return b.toString();}
    private static MessageDigest digest()throws IOException{try{return MessageDigest.getInstance("SHA-256");}catch(Exception e){throw new IOException(e);}}
    private static String hash(File f)throws IOException{MessageDigest d=digest();try(InputStream in=new FileInputStream(f)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}return hex(d.digest());}
    private static String hash(String s)throws IOException{return hex(digest().digest(s.getBytes(StandardCharsets.UTF_8)));}
    private static long copy(InputStream in,OutputStream out,long limit)throws IOException{
        byte[] b=new byte[32768];long total=0;int n;while((n=in.read(b))!=-1){total+=n;if(total>limit)throw new IOException("Backup size limit exceeded");out.write(b,0,n);}return total;
    }
    public static void write(Context c,JSONObject data,OutputStream output)throws Exception {
        Map<String,JSONArray> tables=tables(data);
        JSONArray assets=new JSONArray();List<File> files=new ArrayList<>();
        Map<String,String> digestNames=new HashMap<>();
        for(String t:new String[]{"school_books","school_book_chapter_pages"}){
            JSONArray rows=tables.get(t);if(rows==null)continue;
            for(int i=0;i<rows.length();i++){
                JSONObject r=rows.getJSONObject(i);
                for(String col:BackupAssetPolicy.fileColumns(t)){
                    String path=r.optString(col);
                    File f=safeSource(c,path);
                    if(f!=null)addAsset(assets,files,digestNames,t,col,identity(tables,t,r),f);
                    else if(!path.isEmpty() && !r.isNull(col))
                        throw new IOException("Full backup incomplete: missing "+t+" / "+col+
                                ". Recover original files before replacing an existing backup.");
                    if("persistent_page_image_path".equals(col)&&!path.isEmpty()){
                        File diagram=safeSource(c,path+".diagram.jpg");
                        if(diagram!=null)addAsset(assets,files,digestNames,t,"diagram",identity(tables,t,r),diagram);
                    }
                }
            }
        }
        for(Map.Entry<String,File> entry:linkedFiles(c,data).entrySet()){
            File file=safeSource(c,entry.getValue().getAbsolutePath());
            if(file!=null)addAsset(assets,files,digestNames,"linked_file","file",entry.getKey(),file);
            else if(entry.getKey().startsWith("note:")||entry.getKey().startsWith("voice:"))
                throw new IOException("Full backup incomplete: a saved note attachment or voice recording is unavailable.");
        }
        data.put("scan_assets",assets);data.put("backup_target","full_archive");
        // Marks archives checked for all nonempty file references, note attachments and linked voice.
        data.put("migration_coverage_version",1);
        sanitizePaths(data);
        byte[] json=data.toString().getBytes(StandardCharsets.UTF_8);
        if(json.length>MAX_JSON||assets.length()>MAX_ENTRIES||files.size()>MAX_ENTRIES)throw new IOException("Backup metadata too large");
        try(ZipOutputStream zip=new ZipOutputStream(output)){
            zip.putNextEntry(new ZipEntry("backup.json"));zip.write(json);zip.closeEntry();
            long total=0;
            for(int i=0;i<files.size();i++){
                File f=files.get(i);zip.putNextEntry(new ZipEntry("files/"+i));
                try(InputStream in=new FileInputStream(f)){total+=copy(in,zip,MAX_FILES-total);}
                zip.closeEntry();
                if(!hash(f).equals(findDigest(assets,"files/"+i)))throw new IOException("Source file changed during backup; retry.");
            }
        }
    }
    /** Match files only to existing profile/note identities. Never crawl private directories. */
    private static Map<String,File> linkedFiles(Context c,JSONObject data)throws JSONException{
        Map<String,JSONArray> ts=tables(data);Map<String,File> found=new HashMap<>();
        JSONArray profiles=ts.get("student_profiles");
        if(profiles!=null)for(int i=0;i<profiles.length();i++){
            JSONObject profile=profiles.getJSONObject(i);
            long rowId=profile.optLong("profile_id",-1),created=profile.optLong("created_at",-1);
            if(rowId>0&&created>0)found.put("avatar:"+identity(ts,"student_profiles",profile),
                    new File(c.getNoBackupFilesDir(),"study-avatar-"+rowId+"-"+created+".png"));
        }
        JSONArray prefs=data.optJSONArray("shared_preferences");
        if(prefs!=null)for(int i=0;i<prefs.length();i++){
            JSONObject pref=prefs.getJSONObject(i);
            String name=pref.optString("preference_name");
            if("study_ai_overlay_preferences".equals(name)){
                JSONObject voiceEntry=pref.getJSONObject("entries").optJSONObject("overlay_chats");
                if(voiceEntry!=null && !voiceEntry.optString("value").isEmpty()){
                    JSONArray chats=new JSONArray(voiceEntry.getString("value"));
                    for(int j=0;j<chats.length();j++){
                        JSONObject notes=chats.getJSONObject(j).optJSONObject("voiceNotes");
                        if(notes==null)continue;
                        Iterator<String> ids=notes.keys();
                        while(ids.hasNext()){
                            String id=ids.next();
                            if(!id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))
                                throw new JSONException("Invalid saved voice note reference");
                            found.put("voice:"+id,new File(c.getFilesDir(),"overlay_voice_notes/"+id+".m4a"));
                        }
                    }
                }
            }
            if(!"study_saathi_notes_v2".equals(name)&&!"study_note_draft_v2".equals(name))continue;
            JSONObject entries=pref.getJSONObject("entries");Iterator<String> keys=entries.keys();
            while(keys.hasNext()){
                JSONObject wrapper=entries.getJSONObject(keys.next());
                JSONObject note;try{note=new JSONObject(wrapper.getString("value"));}catch(JSONException invalid){continue;}
                String noteId=note.optString("id");long profileId=note.optLong("profile",0);
                if(noteId.isEmpty()||profileId<=0)continue;
                JSONObject profile=row(ts,"student_profiles",Long.toString(profileId));
                if(profile==null)continue;
                JSONArray files=note.optJSONArray("files");if(files==null)continue;
                for(int f=0;f<files.length();f++){
                    JSONObject obj=files.optJSONObject(f);if(obj==null)continue;
                    String key=obj.optString("file");
                    if(key.isEmpty())continue; // chapter/page references have no separate file
                    if(!key.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))
                        throw new JSONException("Invalid saved note attachment reference");
                    String id="note:"+identity(ts,"student_profiles",profile)+"/"+noteId.length()+":"+noteId+"/"+key;
                    found.put(id,new File(c.getFilesDir(),"study_note_files/"+profileId+"/"+key));
                }
            }
        }
        // Parent photo is tied to a verified account, not a reusable SQLite row ID.
        String uid=data.optString("owner_uid","");
        if(!uid.isEmpty())found.put("parent-avatar:"+uid,new File(c.getNoBackupFilesDir(),"parent-avatar-"+android.net.Uri.encode(uid)+".png"));
        return found;
    }
    private static boolean installMissing(Context c,File source,File target,String sha)throws Exception{
        if(target.exists())return false;
        File parent=target.getParentFile();
        if(parent==null||(!parent.isDirectory()&&!parent.mkdirs()))throw new IOException("Cannot create attachment directory");
        String canonical=target.getCanonicalPath();
        if(!canonical.startsWith(c.getFilesDir().getCanonicalPath()+File.separator)
                &&!canonical.startsWith(c.getNoBackupFilesDir().getCanonicalPath()+File.separator))throw new IOException("Invalid destination");
        if(!sha.equals(hash(source)))throw new IOException("Attachment checksum mismatch");
        File tmp=File.createTempFile("restore-",".tmp",parent);
        try{
            try(InputStream in=new FileInputStream(source);OutputStream out=new FileOutputStream(tmp)){copy(in,out,MAX_FILES);}
            if(target.exists())return false;
            if(!tmp.renameTo(target))throw new IOException("Cannot recover attachment");
            return true;
        }finally{tmp.delete();}
    }
    private static String findDigest(JSONArray a,String entry)throws JSONException{
        for(int i=0;i<a.length();i++){JSONObject x=a.getJSONObject(i);if(entry.equals(x.getString("entry")))return x.getString("sha256");}throw new JSONException("Missing entry");
    }
    private static void addAsset(JSONArray assets,List<File> files,Map<String,String> names,String table,String column,String id,File file)throws Exception {
        String sha=hash(file);String name=names.get(sha);
        if(name==null){name="files/"+files.size();files.add(file);names.put(sha,name);}
        String extension=file.getName().contains(".")?file.getName().substring(file.getName().lastIndexOf('.')).toLowerCase(Locale.US):"";
        if(!extension.matches("\\.(?:pdf|jpe?g|png|webp|epub|txt|html|zip|m4a)"))extension="";
        assets.put(new JSONObject().put("table",table).put("column",column).put("identity",id)
                .put("entry",name).put("sha256",sha).put("bytes",file.length()).put("extension",extension));
    }
    /** Derived diagram crops are digital assets, never the original scanned page. */
    public static void addDigitalDiagrams(Context c,JSONObject data)throws JSONException,IOException {
        Map<String,JSONArray> ts=tables(data);JSONArray pages=ts.get("school_book_chapter_pages"), out=new JSONArray();
        long total=0;
        if(pages!=null)for(int i=0;i<pages.length();i++){
            JSONObject page=pages.getJSONObject(i);String path=page.optString("persistent_page_image_path");
            if(path.isEmpty())continue;
            File diagram=safeSource(c,path+".diagram.jpg");
            if(diagram==null)continue;
            total+=diagram.length();
            if(total>com.tridev.studysaathi.cloud.CloudBackupLimits.MAX_DIGITAL_IMAGE_BYTES)throw new IOException("Digital diagrams exceed cloud backup limit. Create a full backup.");
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=new FileInputStream(diagram)){copy(in,bytes,com.tridev.studysaathi.cloud.CloudBackupLimits.MAX_DIGITAL_IMAGE_BYTES);}
            byte[] content=bytes.toByteArray();
            out.put(new JSONObject().put("identity",identity(ts,"school_book_chapter_pages",page))
                    .put("sha256",hex(digest().digest(content)))
                    .put("data",Base64.encodeToString(content,Base64.NO_WRAP)));
        }
        JSONArray avatars=new JSONArray();
        for(Map.Entry<String,File> e:linkedFiles(c,data).entrySet()){
            if(!e.getKey().startsWith("avatar:")&&!e.getKey().startsWith("parent-avatar:"))continue;
            File image=safeSource(c,e.getValue().getAbsolutePath());if(image==null)continue;
            total+=image.length();
            if(total>com.tridev.studysaathi.cloud.CloudBackupLimits.MAX_DIGITAL_IMAGE_BYTES)throw new IOException("Digital images exceed cloud backup limit. Create a full backup.");
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=new FileInputStream(image)){copy(in,bytes,com.tridev.studysaathi.cloud.CloudBackupLimits.MAX_DIGITAL_IMAGE_BYTES);}
            byte[] content=bytes.toByteArray();
            avatars.put(new JSONObject().put("identity",e.getKey()).put("sha256",hex(digest().digest(content))).put("data",Base64.encodeToString(content,Base64.NO_WRAP)));
        }
        data.put("profile_images",avatars);
        data.put("digital_diagrams",out);
    }
    public static int recoverDigitalDiagrams(Context c,SupportSQLiteDatabase db,JSONObject backup,JSONObject current)throws Exception{
        JSONArray assets=backup.optJSONArray("digital_diagrams");if(assets==null)return 0;
        Map<String,JSONArray> ts=tables(current);JSONArray pages=ts.get("school_book_chapter_pages");
        if(pages==null)return 0;
        Map<String,JSONObject> targets=new HashMap<>();Set<String> duplicates=new HashSet<>();
        for(int i=0;i<pages.length();i++){
            JSONObject page=pages.getJSONObject(i);String id=identity(ts,"school_book_chapter_pages",page);
            if(targets.put(id,page)!=null)duplicates.add(id);
        }
        File root=new File(c.getFilesDir(),"book_learning_pages");if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Cannot create document directory");
        long total=0;int count=0;db.beginTransaction();
        try{
            for(int i=0;i<assets.length();i++){
                JSONObject asset=assets.getJSONObject(i);String id=asset.getString("identity");
                byte[] data=Base64.decode(asset.getString("data"),Base64.NO_WRAP);total+=data.length;
                if(total>com.tridev.studysaathi.cloud.CloudBackupLimits.MAX_DIGITAL_IMAGE_BYTES||!hex(digest().digest(data)).equals(asset.getString("sha256")))throw new IOException("Invalid digital diagram");
                JSONObject page=targets.get(id);if(page==null||duplicates.contains(id))continue;
                String path=page.optString("persistent_page_image_path");
                File scan=new File(path);
                if(path.isEmpty()||!scan.getCanonicalPath().startsWith(root.getCanonicalPath()+File.separator))
                    scan=new File(root,hash(id)+".jpg");
                File diagram=new File(scan.getAbsolutePath()+".diagram.jpg");
                if(!diagram.exists()){
                    File temp=File.createTempFile("diagram-",".tmp",root);
                    try{try(OutputStream out=new FileOutputStream(temp)){out.write(data);}if(!temp.renameTo(diagram))throw new IOException("Cannot restore diagram");}finally{temp.delete();}
                    count++;
                }
                if(!scan.getAbsolutePath().equals(path)){
                    ContentValues v=new ContentValues();v.put("persistent_page_image_path",scan.getAbsolutePath());
                    if(db.update("school_book_chapter_pages",SQLiteDatabase.CONFLICT_ABORT,v,"chapter_page_row_id=?",new Object[]{page.getString("chapter_page_row_id")})!=1)throw new IOException("Page no longer exists");
                }
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        return count;
    }
    public static int recoverProfileImages(Context c,JSONObject backup,JSONObject current)throws Exception{
        JSONArray images=backup.optJSONArray("profile_images");if(images==null)return 0;
        Map<String,File> targets=linkedFiles(c,current);long total=0;int count=0;
        for(int i=0;i<images.length();i++){
            JSONObject asset=images.getJSONObject(i);String id=asset.getString("identity");
            if(!id.startsWith("avatar:")&&!id.startsWith("parent-avatar:"))throw new IOException("Invalid profile image");
            byte[] bytes=Base64.decode(asset.getString("data"),Base64.NO_WRAP);total+=bytes.length;
            String sha=asset.getString("sha256");
            if(total>com.tridev.studysaathi.cloud.CloudBackupLimits.MAX_DIGITAL_IMAGE_BYTES||!sha.equals(hex(digest().digest(bytes))))throw new IOException("Invalid profile image checksum");
            File dst=targets.get(id);if(dst==null||dst.exists())continue;
            File stage=File.createTempFile("avatar-",".tmp",c.getCacheDir());
            try{try(OutputStream out=new FileOutputStream(stage)){out.write(bytes);}if(installMissing(c,stage,dst,sha))count++;}finally{stage.delete();}
        }
        return count;
    }
    public static void sanitizePaths(JSONObject data)throws JSONException{
        for(JSONArray a:tables(data).values())for(int i=0;i<a.length();i++){
            JSONObject r=a.getJSONObject(i);Iterator<String> keys=r.keys();
            while(keys.hasNext()){String k=keys.next();if(BackupAssetPolicy.isFileColumn(k))r.put(k,"");}
        }
    }
    /** Verify complete ZIP, manifest and each declared asset without extracting files. */
    public static void verify(File file)throws Exception{
        try(ZipFile zip=new ZipFile(file)){
            ZipEntry manifest=zip.getEntry("backup.json");
            if(manifest==null||manifest.isDirectory())throw new IOException("Missing backup manifest");
            ByteArrayOutputStream metadata=new ByteArrayOutputStream();
            try(InputStream in=zip.getInputStream(manifest)){copy(in,metadata,MAX_JSON);}
            byte[] raw=metadata.toByteArray();
            CRC32 crc=new CRC32();crc.update(raw);
            if(manifest.getCrc()!=crc.getValue()||manifest.getSize()!=raw.length)throw new IOException("Manifest checksum mismatch");
            JSONObject root=new JSONObject(new String(raw,StandardCharsets.UTF_8));
            if(!"study_saathi_backup".equals(root.optString("backup_format"))
                    ||!"full_archive".equals(root.optString("backup_target")))throw new IOException("Not a full Study Saathi backup");
            tables(root);root.getJSONArray("shared_preferences");
            JSONArray assets=root.getJSONArray("scan_assets");
            if(assets.length()>MAX_ENTRIES)throw new IOException("Too many assets");
            Map<String,String> expected=new HashMap<>();
            Map<String,Long> lengths=new HashMap<>();
            for(int i=0;i<assets.length();i++){
                JSONObject a=assets.getJSONObject(i);String name=a.getString("entry"),sha=a.getString("sha256");long length=a.getLong("bytes");
                if(!name.matches("files/[0-9]{1,6}")||!sha.matches("[a-f0-9]{64}")||length<0)throw new IOException("Invalid asset");
                String previous=expected.put(name,sha);Long oldLength=lengths.put(name,length);
                if(previous!=null&&(!previous.equals(sha)||!Objects.equals(oldLength,length)))throw new IOException("Conflicting asset metadata");
            }
            Set<String> seen=new HashSet<>();
            Enumeration<? extends ZipEntry> entries=zip.entries();long total=0;
            while(entries.hasMoreElements()){
                ZipEntry entry=entries.nextElement();
                if(!seen.add(entry.getName())||entry.isDirectory())throw new IOException("Duplicate or invalid archive entry");
                if("backup.json".equals(entry.getName()))continue;
                String sha=expected.remove(entry.getName());
                Long length=lengths.get(entry.getName());
                if(sha==null||length==null||length!=entry.getSize()||length>MAX_FILES-total)throw new IOException("Unexpected or oversized archive asset");
                MessageDigest hash=digest();CRC32 fileCrc=new CRC32();long actual=0;
                try(InputStream in=zip.getInputStream(entry)){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1){actual+=n;if(actual>length)throw new IOException("Asset size mismatch");hash.update(buffer,0,n);fileCrc.update(buffer,0,n);}}
                if(actual!=length||!sha.equals(hex(hash.digest()))||entry.getCrc()!=fileCrc.getValue())throw new IOException("Corrupt archive asset");
                total+=actual;
            }
            if(!expected.isEmpty()||!seen.contains("backup.json"))throw new IOException("Missing archive asset");
        }
    }
    public static Loaded read(Context c,InputStream input)throws Exception{
        try(BufferedInputStream in=new BufferedInputStream(input)){
            in.mark(4);int first=in.read(),second=in.read();in.reset();
            if(first!='P'||second!='K'){ByteArrayOutputStream bytes=new ByteArrayOutputStream();copy(in,bytes,MAX_JSON);return new Loaded(new JSONObject(bytes.toString("UTF-8")),null);}
            File dir=new File(c.getCacheDir(),"restore-"+UUID.randomUUID());if(!dir.mkdir())throw new IOException("Cannot stage backup");
            Loaded result=null;boolean ok=false;
            try(ZipInputStream zip=new ZipInputStream(in)){
                ZipEntry e=zip.getNextEntry();if(e==null||!"backup.json".equals(e.getName()))throw new IOException("Missing backup manifest");
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();copy(zip,bytes,MAX_JSON);zip.closeEntry();
                JSONObject root=new JSONObject(bytes.toString("UTF-8"));result=new Loaded(root,dir);
                JSONArray a=root.getJSONArray("scan_assets");if(a.length()>MAX_ENTRIES)throw new IOException("Too many assets");
                Map<String,String> expected=new HashMap<>();
                Map<String,Long> lengths=new HashMap<>();
                for(int i=0;i<a.length();i++){JSONObject x=a.getJSONObject(i);String name=x.getString("entry"),sha=x.getString("sha256");long size=x.getLong("bytes");if(!name.matches("files/[0-9]{1,6}")||!sha.matches("[a-f0-9]{64}")||size<0||size>MAX_FILES)throw new IOException("Invalid asset");String previous=expected.put(name,sha);Long old=lengths.put(name,size);if(previous!=null&&(!previous.equals(sha)||!Objects.equals(old,size)))throw new IOException("Conflicting asset");}
                long total=0;
                while((e=zip.getNextEntry())!=null){String name=e.getName();String sha=expected.remove(name);if(sha==null||e.isDirectory())throw new IOException("Unexpected archive entry");File f=new File(dir,name.substring(6));
                    long size=lengths.get(name);if(size>MAX_FILES-total)throw new IOException("Backup size limit exceeded");
                    try(OutputStream out=new FileOutputStream(f)){long actual=copy(zip,out,size);if(actual!=size)throw new IOException("Asset size mismatch");total+=actual;}zip.closeEntry();if(!sha.equals(hash(f)))throw new IOException("Corrupt scan file");}
                if(!expected.isEmpty())throw new IOException("Missing scan files");
                ok=true;return result;
            }finally{if(!ok){if(result!=null)result.close();else new Loaded(new JSONObject(),dir).close();}}
        }
    }
    public static int recover(Context c,SupportSQLiteDatabase db,Loaded loaded,JSONObject current)throws Exception{
        if(loaded==null||loaded.folder==null)return 0;
        Map<String,JSONArray> ts=tables(current);JSONArray assets=loaded.data.getJSONArray("scan_assets");
        Map<String,JSONObject> targets=new HashMap<>();Set<String> ambiguous=new HashSet<>();
        for(String t:new String[]{"school_books","school_book_chapter_pages"}){
            JSONArray rows=ts.get(t);if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject r=rows.getJSONObject(i);String id=identity(ts,t,r);if(targets.put(id,r)!=null)ambiguous.add(id);}
        }
        Map<String,File> linked=linkedFiles(c,current);
        int count=0;db.beginTransaction();
        try{
            for(int i=0;i<assets.length();i++){JSONObject a=assets.getJSONObject(i);String table=a.getString("table"),column=a.getString("column"),id=a.getString("identity");
                if("linked_file".equals(table)&&"file".equals(column)){
                    File target=linked.get(id);
                    if(target!=null&&installMissing(c,new File(loaded.folder,a.getString("entry").substring(6)),target,a.getString("sha256")))count++;
                    continue;
                }
                if(!"school_books".equals(table)&&!"school_book_chapter_pages".equals(table))throw new IOException("Unsupported asset table");
                boolean diagram="diagram".equals(column)&&"school_book_chapter_pages".equals(table);
                if(!diagram&&!Arrays.asList(BackupAssetPolicy.fileColumns(table)).contains(column))throw new IOException("Unsupported asset field");
                JSONObject r=targets.get(id);if(r==null||ambiguous.contains(id)||!id.contains("/"+table+":"))continue;
                String key=BackupAssetPolicy.primaryKey(table);String pathColumn=diagram?"persistent_page_image_path":column;
                String old=r.optString(pathColumn);
                if(!diagram&&existing(c,old))continue;
                if(diagram&&!old.isEmpty()&&existing(c,old+".diagram.jpg"))continue;
                String sha=a.getString("sha256");File source=new File(loaded.folder,a.getString("entry").substring(6));if(!sha.equals(hash(source)))throw new IOException("Corrupt staged file");
                File root=new File(c.getFilesDir(),"school_book_chapter_pages".equals(table)?"book_learning_pages":"restored_book_files");
                if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Cannot create restore directory");
                String diagramPath=old;
                if(diagram&&(old.isEmpty()||!new File(old).getCanonicalPath().startsWith(root.getCanonicalPath()+File.separator)))
                    diagramPath=new File(root,hash(id)+".jpg").getAbsolutePath();
                String extension=a.optString("extension","");
                if(!extension.matches("\\.(?:pdf|jpe?g|png|webp|epub|txt|html|zip|m4a)"))extension=column.endsWith("file_path")?".pdf":".jpg";
                File dest=diagram?new File(diagramPath+".diagram.jpg"):new File(root,hash(id+"|"+column+"|"+sha)+extension);
                if(!dest.exists()){File tmp=File.createTempFile("restore-",".tmp",root);try{try(InputStream in=new FileInputStream(source);OutputStream out=new FileOutputStream(tmp)){copy(in,out,MAX_FILES);}if(!tmp.renameTo(dest))throw new IOException("Cannot install scan");}finally{tmp.delete();}}
                if(!sha.equals(hash(dest)))throw new IOException("Destination checksum mismatch");
                if(!diagram&&"persistent_page_image_path".equals(column)&&!old.isEmpty()){
                    File oldDiagram=safeSource(c,old+".diagram.jpg"), newDiagram=new File(dest.getAbsolutePath()+".diagram.jpg");
                    if(oldDiagram!=null&&!newDiagram.exists()){
                        File tmp=File.createTempFile("diagram-",".tmp",root);
                        try{try(InputStream in=new FileInputStream(oldDiagram);OutputStream out=new FileOutputStream(tmp)){copy(in,out,MAX_FILES);}if(!tmp.renameTo(newDiagram))throw new IOException("Cannot preserve diagram");}finally{tmp.delete();}
                    }
                }
                if(!diagram){ContentValues v=new ContentValues();v.put(column,dest.getAbsolutePath());if(db.update(table,SQLiteDatabase.CONFLICT_ABORT,v,key+"=?",new Object[]{r.getString(key)})!=1)throw new IOException("Page changed during restore");r.put(column,dest.getAbsolutePath());}
                if(diagram&&!diagramPath.equals(old)){
                    ContentValues v=new ContentValues();v.put(pathColumn,diagramPath);
                    if(db.update(table,SQLiteDatabase.CONFLICT_ABORT,v,key+"=?",new Object[]{r.getString(key)})!=1)throw new IOException("Page changed during restore");
                    r.put(pathColumn,diagramPath);
                }
                count++;
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        return count;
    }
}

