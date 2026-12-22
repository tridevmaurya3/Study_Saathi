package com.tridev.studysaathi;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.android.gms.tasks.Tasks;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import com.tridev.studysaathi.BuildConfig;

/** No tokens in URLs, preferences, logs or request state. Only the explicitly approved fixed HTTPS origin. */
final class PrivateReleaseClient {
    private static final String ROOT="https://family-registry-release-test.study-saathi-tridev-ai.workers.dev/v1/private-release/";
    private final FirebaseAuth host,shared;
    private final String hostUid,sharedUid;
    private final boolean reviewer;
    static boolean enabled(){return !BuildConfig.DEBUG&&BuildConfig.DIGITAL_STUDY_PRIVATE_RELEASE_TRANSPORT&&"https://family-registry-release-test.study-saathi-tridev-ai.workers.dev".equals(BuildConfig.DIGITAL_STUDY_PRIVATE_RELEASE_ORIGIN);}
    PrivateReleaseClient(FirebaseAuth host,FirebaseAuth shared,boolean reviewer){
        this.host=host;this.shared=shared;this.reviewer=reviewer;
        this.hostUid=uid(host);this.sharedUid=uid(shared);
        if(!current())throw new IllegalStateException("Release transport unavailable");
    }
    private static String uid(FirebaseAuth auth){FirebaseUser u=auth.getCurrentUser();return u==null?"":u.getUid();}
    private static String google(FirebaseUser u){if(u!=null&&u.isEmailVerified())for(com.google.firebase.auth.UserInfo i:u.getProviderData())if("google.com".equals(i.getProviderId()))return i.getUid();return "";}
    boolean current(){FirebaseUser a=host.getCurrentUser(),b=shared.getCurrentUser();return enabled()&&!hostUid.isEmpty()&&!sharedUid.isEmpty()&&hostUid.equals(uid(host))&&sharedUid.equals(uid(shared))&&!google(a).isEmpty()&&google(a).equals(google(b));}
    static boolean valid(String s){return s!=null&&s.matches("[a-f0-9]{48}");}
    static JSONObject args(String... values)throws JSONException{
        if(values.length%2!=0)throw new JSONException("Invalid request");
        JSONObject o=new JSONObject();for(int i=0;i<values.length;i+=2){if(!valid(values[i+1]))throw new JSONException("Invalid capability");o.put(values[i],values[i+1]);}return o;
    }
    private String token(FirebaseAuth auth,boolean fresh)throws Exception{
        try{
            FirebaseUser user=auth.getCurrentUser();if(user==null||!current())throw new IOException();
            String value=Tasks.await(user.getIdToken(fresh),10,TimeUnit.SECONDS).getToken();
            if(!current()||value==null||value.length()>12000)throw new IOException();
            return value;
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new PrivateReleaseDiagnostics.Failure("LOCAL_AUTH");}
        catch(Exception e){throw new PrivateReleaseDiagnostics.Failure("LOCAL_AUTH");}
    }
    private static byte[] readBounded(InputStream stream,int max)throws IOException{
        if(stream==null)throw new IOException();
        try(InputStream in=stream;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[512];int n;while((n=in.read(b))!=-1){if(out.size()+n>max)throw new IOException();out.write(b,0,n);}
            return out.toByteArray();
        }
    }
    JSONObject call(String route,JSONObject request)throws Exception{
        if(!current()||!(reviewer?Arrays.asList("review","approve","reject"):Arrays.asList("start","receive","cancel")).contains(route))throw new IOException("Unavailable");
        request=new JSONObject(request.toString());
        boolean fresh=!"receive".equals(route)&&!"cancel".equals(route);
        String share=token(shared,fresh);
        if(!current()||share==null||share.length()>12000)throw new IOException("Unavailable");
        request.put("sharedIdToken",share);
        if(reviewer){String family=token(host,true);if(!current()||family==null||family.length()>12000)throw new IOException("Unavailable");request.put("familyIdToken",family);}
        javax.net.ssl.HttpsURLConnection c=(javax.net.ssl.HttpsURLConnection)new URL(ROOT+route).openConnection(java.net.Proxy.NO_PROXY);
        try{
            if(!current())throw new IOException("Unavailable");
            c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(7000);c.setReadTimeout(22000);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Cache-Control","no-store");
            byte[] data=request.toString().getBytes(StandardCharsets.UTF_8);
            if(data.length>26000)throw new IOException("Unavailable");
            c.setFixedLengthStreamingMode(data.length);try(OutputStream out=c.getOutputStream()){out.write(data);}finally{Arrays.fill(data,(byte)0);}
            int http=c.getResponseCode();
            if(!current())throw new PrivateReleaseDiagnostics.Failure("LOCAL_AUTH");
            if(http!=200){
                String code=null;
                // A fixed status-based fallback is used for old workers or malformed errors.
                if(PrivateReleaseDiagnostics.noStore(c.getHeaderField("Cache-Control"))){
                    try{JSONObject error=new JSONObject(new String(readBounded(c.getErrorStream(),2048),StandardCharsets.UTF_8));if(error.length()==1&&error.opt("error") instanceof String)code=error.getString("error");}catch(Exception ignored){}
                }
                throw new PrivateReleaseDiagnostics.Failure(PrivateReleaseDiagnostics.responseCode(http,code));
            }
            if(!PrivateReleaseDiagnostics.noStore(c.getHeaderField("Cache-Control")))throw new PrivateReleaseDiagnostics.Failure("RESPONSE_INVALID");
            return new JSONObject(new String(readBounded(c.getInputStream(),8192),StandardCharsets.UTF_8));
        }catch(PrivateReleaseDiagnostics.Failure e){throw e;}
        catch(javax.net.ssl.SSLException e){throw new PrivateReleaseDiagnostics.Failure("TLS_FAILURE");}
        catch(java.net.SocketTimeoutException e){throw new PrivateReleaseDiagnostics.Failure("NETWORK_TIMEOUT");}
        catch(IOException e){throw new PrivateReleaseDiagnostics.Failure("NETWORK_FAILURE");}
        catch(JSONException e){throw new PrivateReleaseDiagnostics.Failure("RESPONSE_INVALID");}
        finally{request.remove("sharedIdToken");request.remove("familyIdToken");c.disconnect();}
    }
    // Accept ONLY the fixed fictional test directory, cannot display any real names.
    static List<String[]> rows(JSONObject p)throws JSONException{
        if(p.length()!=6||!Integer.valueOf(1).equals(p.get("version"))||!Boolean.FALSE.equals(p.get("sharingGranted"))||!Boolean.FALSE.equals(p.get("profileMappingGranted"))||!"demo-family".equals(p.get("familyId"))||!"GUARDIAN".equals(p.get("memberRole")))throw new JSONException("Unsafe preview");
        JSONArray a=p.getJSONArray("rows");String[][] fixed={{"demo-guardian","Demo Mother","GUARDIAN"},{"demo-child-a","Demo Child A","CHILD"},{"demo-child-c","Demo Child C","CHILD"}};
        if(a.length()!=fixed.length)throw new JSONException("Unsafe rows");
        List<String[]> rows=new ArrayList<>();for(int i=0;i<fixed.length;i++){JSONObject r=a.getJSONObject(i);String[] f=fixed[i];if(r.length()!=3||!f[0].equals(r.get("profileId"))||!f[1].equals(r.get("name"))||!f[2].equals(r.get("relationship")))throw new JSONException("Unsafe rows");rows.add(new String[]{f[2],f[1]});}
        return rows;
    }
}

