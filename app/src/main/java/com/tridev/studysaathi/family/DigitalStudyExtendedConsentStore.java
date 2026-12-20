package com.tridev.studysaathi.family;

import android.content.Context;
import android.util.AtomicFile;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Candidate explicit extended-category consent receipt, independent of existing
 * pilot subscriptions. No caller may treat it as a server grant or enable upload.
 * The confirmation caller must verify the current recipient pointer, grant,
 * both accounts and exact local student, then obtain fresh informed consent.
 */
final class DigitalStudyExtendedConsentStore {
    private static final Object LOCK=new Object();
    private static final int VERSION=1;
    private final File directory;

    DigitalStudyExtendedConsentStore(Context context){
        this(new File(context.getNoBackupFilesDir(),"digital_study_extended_consent_v1"));
    }
    DigitalStudyExtendedConsentStore(File directory){this.directory=directory;}

    static final class Binding {
        final String project,owner,host,link,student,recipient;
        final long profile,created;
        Binding(String project,String owner,String host,String link,String student,String recipient,long profile,long created){
            if(!identity(project)||!identity(owner)||!identity(host)||!identity(recipient)||owner.equals(recipient)
                    ||!DigitalStudyPairingRepository.validId(link)||!DigitalStudyPairingRepository.validId(student)
                    ||profile<=0||created<=0)throw new IllegalArgumentException("Invalid extended consent identity");
            this.project=project;this.owner=owner;this.host=host;this.link=link;
            this.student=student;this.recipient=recipient;this.profile=profile;this.created=created;
        }
        private static boolean identity(String x){return x!=null&&!x.isEmpty()&&!x.contains("/")&&!x.contains("\n")&&!x.contains("\r")&&x.length()<=256;}
        boolean same(Binding b){
            return b!=null&&project.equals(b.project)&&owner.equals(b.owner)&&host.equals(b.host)&&
                    link.equals(b.link)&&student.equals(b.student)&&recipient.equals(b.recipient)&&
                    profile==b.profile&&created==b.created;
        }
    }

    static final class Receipt {
        final Binding binding;
        final String generation;
        final List<String> scopes;
        final long confirmedAt;
        private Receipt(Binding binding,String generation,List<String> scopes,long confirmedAt){
            this.binding=binding;this.generation=generation;
            this.scopes=Collections.unmodifiableList(new ArrayList<>(scopes));this.confirmedAt=confirmedAt;
        }
        /** No silent expansion or narrowed substitute of what the owner confirmed. */
        boolean matchesServer(Binding current,List<?> verified){
            return binding.same(current)&&scopes.equals(DigitalStudyPublicationPolicy.allowedScopes(verified,scopes));
        }
    }

    private File file(Binding b){return file(b.project,b.owner,b.link);}
    private File file(String project,String owner,String link){
        return new File(directory,DigitalStudyTextChunks.digest(project+"\n"+owner+"\n"+link)+".json");
    }

    /** Only called after a future approved consent UI confirms exactly these scopes.
     * Merely checking boxes or having a broad pairing grant never writes a receipt.
     */
    Receipt confirm(Binding binding,List<?> verified,List<?> explicitlyConfirmed,long now) throws Exception {
        if(explicitlyConfirmed==null||now<=0)throw new IllegalArgumentException("Fresh consent required");
        List<String> scopes=DigitalStudyPublicationPolicy.allowedScopes(verified,explicitlyConfirmed);
        if(scopes.isEmpty()||scopes.size()!=explicitlyConfirmed.size()||!explicitlyConfirmed.containsAll(scopes))
            throw new IllegalArgumentException("Consent must exactly match verified supported scopes");
        Receipt receipt=new Receipt(binding,UUID.randomUUID().toString(),scopes,now);
        synchronized(LOCK){
            if(!directory.isDirectory()&&!directory.mkdirs())throw new IllegalStateException("Consent storage unavailable");
            AtomicFile atomic=new AtomicFile(file(binding));
            FileOutputStream out=null;
            try{
                out=atomic.startWrite();
                out.write(serialize(receipt).toString().getBytes(StandardCharsets.UTF_8));
                atomic.finishWrite(out);
            }catch(Exception e){if(out!=null)atomic.failWrite(out);throw e;}
            // Do not start work if storage could not be read back.
            if(!sameReceipt(receipt,readLocked(binding)))throw new IllegalStateException("Consent persistence unverified");
            return receipt;
        }
    }

    Receipt read(Binding binding){
        synchronized(LOCK){return readLocked(binding);}
    }

    private Receipt readLocked(Binding binding){
        try{
            File entry=file(binding);
            if(entry.length()>16384)return null;
            JSONObject json=new JSONObject(new String(new AtomicFile(entry).readFully(),StandardCharsets.UTF_8));
            if(json.getInt("version")!=VERSION)return null;
            Binding stored=new Binding(json.getString("project"),json.getString("owner"),json.getString("host"),
                    json.getString("link"),json.getString("student"),json.getString("recipient"),
                    json.getLong("profile"),json.getLong("created"));
            if(!binding.same(stored))return null;
            String generation=json.getString("generation");
            if(!UUID.fromString(generation).toString().equals(generation))return null;
            long at=json.getLong("confirmed_at");if(at<=0)return null;
            JSONArray arr=json.getJSONArray("scopes");List<String> scopes=new ArrayList<>();
            for(int i=0;i<arr.length();i++)scopes.add(arr.getString(i));
            if(scopes.isEmpty()||!scopes.equals(DigitalStudyPublicationPolicy.allowedScopes(DigitalStudyPublicationPolicy.remoteScopes(scopes),scopes)))return null;
            return new Receipt(stored,generation,scopes,at);
        }catch(Exception absentOrInvalid){return null;}
    }

    private static JSONObject serialize(Receipt r) throws Exception {
        Binding b=r.binding;
        return new JSONObject().put("version",VERSION).put("project",b.project).put("owner",b.owner)
                .put("host",b.host).put("link",b.link).put("student",b.student).put("recipient",b.recipient)
                .put("profile",b.profile).put("created",b.created).put("generation",r.generation)
                .put("confirmed_at",r.confirmedAt).put("scopes",new JSONArray(r.scopes));
    }

    private static boolean sameReceipt(Receipt expected,Receipt actual){
        return expected!=null&&actual!=null&&expected.binding.same(actual.binding)&&
                expected.generation.equals(actual.generation)&&expected.scopes.equals(actual.scopes)&&
                expected.confirmedAt==actual.confirmedAt;
    }

    /** Guard one bounded local staging action, not a network write. Pause or
     * replacement of a receipt fences previously started callbacks.
     */
    boolean withCurrent(Receipt receipt,BooleanSupplier accountsStillMatch,BooleanSupplier action){
        if(receipt==null||accountsStillMatch==null||action==null)return false;
        synchronized(LOCK){
            if(!accountsStillMatch.getAsBoolean()||!sameReceipt(receipt,readLocked(receipt.binding)))return false;
            return action.getAsBoolean();
        }
    }

    // One bounded retry journal per binding. Other workers may replace it,
    // in which case both permitted histories are conservatively revisited.
    private AtomicFile historyFile(Receipt r){
        return new AtomicFile(new File(file(r.binding).getPath()+".history"));
    }
    int pendingHistories(Receipt r,UUID work){
        synchronized(LOCK){
            if(!sameReceipt(r,readLocked(r.binding)))return 0;
            try{
                JSONObject state=new JSONObject(new String(historyFile(r).readFully(),StandardCharsets.UTF_8));
                return r.generation.equals(state.getString("generation")) && work.toString().equals(state.getString("work"))
                        ? state.getInt("pending") : 0;
            }catch(Exception missing){return 0;}
        }
    }
    boolean saveHistories(Receipt r,UUID work,int pending,BooleanSupplier accounts){
        return withCurrent(r,accounts,()->{
            AtomicFile atomic=historyFile(r);
            if(pending==0){atomic.delete();return true;}
            FileOutputStream out=null;
            try{
                JSONObject state=new JSONObject().put("generation",r.generation)
                        .put("work",work.toString()).put("pending",pending);
                out=atomic.startWrite();
                out.write(state.toString().getBytes(StandardCharsets.UTF_8));
                atomic.finishWrite(out);
                return pendingHistories(r,work)==pending;
            }catch(Exception e){if(out!=null)atomic.failWrite(out);return false;}
        });
    }

    private File cursorFile(Binding b){return new File(file(b).getPath()+".cursor");}
    long quizCursor(Receipt r){
        synchronized(LOCK){
            if(!sameReceipt(r,readLocked(r.binding)))return 0;
            try{
                JSONObject j=new JSONObject(new String(new AtomicFile(cursorFile(r.binding)).readFully(),StandardCharsets.UTF_8));
                return r.generation.equals(j.getString("generation"))?Math.max(0,j.getLong("after")):0;
            }catch(Exception invalid){return 0;}
        }
    }
    boolean saveQuizCursor(Receipt r,long after,BooleanSupplier accounts){
        if(r==null||!r.scopes.contains("quiz_results")||after<0)return false;
        return withCurrent(r,accounts,()->{
            AtomicFile atomic=new AtomicFile(cursorFile(r.binding));FileOutputStream out=null;
            try{
                out=atomic.startWrite();
                out.write(new JSONObject().put("generation",r.generation).put("after",after).toString().getBytes(StandardCharsets.UTF_8));
                atomic.finishWrite(out);return true;
            }catch(Exception e){if(out!=null)atomic.failWrite(out);return false;}
        });
    }

    private File smartCursorFile(Binding b){return new File(file(b).getPath()+".smart-cursor");}
    private static boolean validSmartCursor(String after){
        return after!=null&&(after.isEmpty()||after.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"));
    }
    String smartCursor(Receipt r){
        synchronized(LOCK){
            if(r==null||!r.scopes.contains(DigitalStudyPublicationPolicy.SMART_EXAM)||!sameReceipt(r,readLocked(r.binding)))return "";
            try{
                JSONObject j=new JSONObject(new String(new AtomicFile(smartCursorFile(r.binding)).readFully(),StandardCharsets.UTF_8));
                String after=j.getString("after");
                return r.generation.equals(j.getString("generation"))&&validSmartCursor(after)?after:"";
            }catch(Exception invalid){return "";}
        }
    }
    boolean saveSmartCursor(Receipt r,String after,BooleanSupplier accounts){
        if(r==null||!r.scopes.contains(DigitalStudyPublicationPolicy.SMART_EXAM)||!validSmartCursor(after))return false;
        return withCurrent(r,accounts,()->{
            AtomicFile atomic=new AtomicFile(smartCursorFile(r.binding));FileOutputStream out=null;
            try{
                out=atomic.startWrite();
                out.write(new JSONObject().put("generation",r.generation).put("after",after).toString().getBytes(StandardCharsets.UTF_8));
                atomic.finishWrite(out);return true;
            }catch(Exception e){if(out!=null)atomic.failWrite(out);return false;}
        });
    }

    List<Receipt> list(){
        synchronized(LOCK){
            List<Receipt> result=new ArrayList<>();
            File[] files=directory.listFiles((dir,name)->name.matches("[a-f0-9]{64}\\.json"));
            if(files==null)return result;
            for(File entry:files){
                try{
                    if(entry.length()>16384)continue;
                    JSONObject j=new JSONObject(new String(new AtomicFile(entry).readFully(),StandardCharsets.UTF_8));
                    Binding b=new Binding(j.getString("project"),j.getString("owner"),j.getString("host"),
                            j.getString("link"),j.getString("student"),j.getString("recipient"),j.getLong("profile"),j.getLong("created"));
                    if(!entry.equals(file(b)))continue;
                    Receipt r=readLocked(b);if(r!=null)result.add(r);
                }catch(Exception ignored){/* Invalid receipt is never scheduled. */}
            }
            return result;
        }
    }

    /** Invalidate any generation for the given isolated project/owner/link.
     * Original educational data and the existing queue are not touched.
     */
    boolean revoke(Binding binding){return revoke(binding.project,binding.owner,binding.link);}
    boolean revoke(String project,String owner,String link){
        synchronized(LOCK){
            File entry=file(project,owner,link);
            new AtomicFile(entry).delete();
            new AtomicFile(new File(entry.getPath()+".cursor")).delete();
            new AtomicFile(new File(entry.getPath()+".smart-cursor")).delete();
            new AtomicFile(new File(entry.getPath()+".history")).delete();
            return !entry.exists()&&!new File(entry.getPath()+".bak").exists()&&!new File(entry.getPath()+".new").exists();
        }
    }
    void revokeAll(){
        synchronized(LOCK){
            File[] files=directory.listFiles((dir,name)->name.matches("[a-f0-9]{64}\\.json(\\.(cursor|smart-cursor|history))?(\\.(bak|new))?"));
            if(files!=null)for(File entry:files){
                String name=entry.getName().substring(0,69);
                new AtomicFile(new File(directory,name)).delete();
                new AtomicFile(new File(directory,name+".cursor")).delete();
                new AtomicFile(new File(directory,name+".smart-cursor")).delete();
                new AtomicFile(new File(directory,name+".history")).delete();
            }
        }
    }
}

