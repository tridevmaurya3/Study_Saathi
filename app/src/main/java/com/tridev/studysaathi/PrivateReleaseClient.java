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
    JSONObject call(String route,JSONObject request)throws Exception{
        if(!current()||!(reviewer?Arrays.asList("review","approve","reject"):Arrays.asList("start","receive","cancel")).contains(route))throw new IOException("Unavailable");
        request=new JSONObject(request.toString());
        boolean fresh=!"receive".equals(route)&&!"cancel".equals(route);
        String share=Tasks.await(shared.getCurrentUser().getIdToken(fresh),10,TimeUnit.SECONDS).getToken();
        if(!current()||share==null||share.length()>12000)throw new IOException("Unavailable");
        request.put("sharedIdToken",share);
        if(reviewer){String family=Tasks.await(host.getCurrentUser().getIdToken(true),10,TimeUnit.SECONDS).getToken();if(!current()||family==null||family.length()>12000)throw new IOException("Unavailable");request.put("familyIdToken",family);}
        javax.net.ssl.HttpsURLConnection c=(javax.net.ssl.HttpsURLConnection)new URL(ROOT+route).openConnection(java.net.Proxy.NO_PROXY);
        try{
            if(!current())throw new IOException("Unavailable");
            c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(7000);c.setReadTimeout(22000);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Cache-Control","no-store");
            byte[] data=request.toString().getBytes(StandardCharsets.UTF_8);
            if(data.length>26000)throw new IOException("Unavailable");
            c.setFixedLengthStreamingMode(data.length);try(OutputStream out=c.getOutputStream()){out.write(data);}finally{Arrays.fill(data,(byte)0);}
            if(c.getResponseCode()!=200||!current()||!"no-store".equals(c.getHeaderField("Cache-Control")))throw new IOException("Unavailable");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[512];int n;while((n=in.read(b))!=-1){if(out.size()+n>8192)throw new IOException("Unavailable");out.write(b,0,n);}
                return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{request.remove("sharedIdToken");request.remove("familyIdToken");c.disconnect();}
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
