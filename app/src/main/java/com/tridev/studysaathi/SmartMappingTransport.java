package com.tridev.studysaathi;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.android.gms.tasks.Tasks;
import org.json.*;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Mapping-specific transport. No tokens stored, no fallback, no arbitrary origin. */
public final class SmartMappingTransport {
    // Only explicitly configured private release APKs may use mapping; server still gates access.
    public static final boolean ENABLED=LiveDirectoryPilotConfig.available();
    private static final String ORIGIN="https://family-smart-mapping-pilot.study-saathi-tridev-ai.workers.dev";
    private final FirebaseAuth host,shared;
    private final String hostUid,sharedUid,subject;
    private final boolean owner;
    private static final Set<String> OWNER=new HashSet<>(Arrays.asList("directory","offer","review","approve","owner-status","revoke"));
    private static final Set<String> SOURCE=new HashSet<>(Arrays.asList("inspect","accept","source-status","publish"));
    public SmartMappingTransport(FirebaseAuth host,FirebaseAuth shared,boolean owner) {
        this.host=host;this.shared=shared;this.owner=owner;
        hostUid=uid(host);sharedUid=uid(shared);subject=google(host.getCurrentUser());
        if(!current())throw new IllegalStateException("Mapping unavailable");
    }
    static String uid(FirebaseAuth a){FirebaseUser u=a.getCurrentUser();return u==null?"":u.getUid();}
    private static String google(FirebaseUser u){
        if(u==null||!u.isEmailVerified())return "";
        String id="";for(com.google.firebase.auth.UserInfo p:u.getProviderData())if("google.com".equals(p.getProviderId())){
            if(!id.isEmpty()||p.getUid()==null)return "";id=p.getUid();
        }return id;
    }
    public boolean current(){
        return ENABLED&&LiveDirectoryPilotConfig.available()&&LiveDirectoryPilotConfig.permitsShared(sharedUid)
            && !owner && !hostUid.isEmpty()&&hostUid.equals(uid(host))&&sharedUid.equals(uid(shared))
            && !subject.isEmpty()&&subject.equals(google(host.getCurrentUser()))&&subject.equals(google(shared.getCurrentUser()));
    }
    public String hostUid(){return hostUid;}
    public String sharedUid(){return sharedUid;}
    private String token(FirebaseAuth a)throws Exception{
        if(!current()||a.getCurrentUser()==null)throw new IOException();
        String t=Tasks.await(a.getCurrentUser().getIdToken(true),15,TimeUnit.SECONDS).getToken();
        if(!current()||t==null||t.length()>8192||!t.matches("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+"))throw new IOException();
        return t;
    }
    public JSONObject post(String route,JSONObject fields)throws Exception{
        if(!current()||!(owner?OWNER:SOURCE).contains(route))throw new IOException("Mapping unavailable");
        HttpsURLConnection c=null;JSONObject body=new JSONObject();
        try{
            body.put("sharedIdToken",token(shared));if(owner)body.put("familyIdToken",token(host));body.put("data",fields);
            c=(HttpsURLConnection)new URL(ORIGIN+"/v1/mapping/"+route).openConnection(Proxy.NO_PROXY);
            c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(7000);c.setReadTimeout(35000);
            c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
            c.setRequestProperty("Cache-Control","no-store");
            byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
            try{if(bytes.length>22000||!current())throw new IOException();c.setFixedLengthStreamingMode(bytes.length);try(OutputStream out=c.getOutputStream()){out.write(bytes);}}finally{Arrays.fill(bytes,(byte)0);}
            if(c.getResponseCode()!=200||!current()||!"no-store".equalsIgnoreCase(c.getHeaderField("Cache-Control")))throw new IOException();
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[512];int n;while((n=in.read(b))!=-1){if(out.size()+n>16384)throw new IOException();out.write(b,0,n);}
                if(!current())throw new IOException();return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{body.remove("sharedIdToken");body.remove("familyIdToken");if(c!=null)c.disconnect();}
    }
    public static JSONObject object(String key,Object value)throws JSONException{return new JSONObject().put(key,value);}
}
