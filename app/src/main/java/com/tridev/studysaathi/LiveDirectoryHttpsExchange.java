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
/** Disabled candidate HTTPS adapter. Approved hostname is pinned; live token authorization remains disabled. */
final class LiveDirectoryHttpsExchange implements LiveDirectoryProtocol.Exchange {
 private static final String APPROVED_ORIGIN=LiveDirectoryPilotConfig.ORIGIN;
 private final FirebaseAuth host,shared;private final String hostUid,sharedUid;
 private final boolean owner;
 LiveDirectoryHttpsExchange(FirebaseAuth host,FirebaseAuth shared,boolean owner){
  if(owner)throw new IllegalArgumentException("Unavailable");this.host=host;this.shared=shared;this.owner=false;hostUid=uid(host);sharedUid=uid(shared);
  if(!current())throw new IllegalStateException("Live directory unavailable");
 }
 private static String uid(FirebaseAuth a){FirebaseUser u=a.getCurrentUser();return u==null?"":u.getUid();}
 private static String google(FirebaseUser u){
  if(u==null||!u.isEmailVerified())return "";
  String id="";for(com.google.firebase.auth.UserInfo i:u.getProviderData())if("google.com".equals(i.getProviderId())){if(!id.isEmpty())return "";id=i.getUid();}
  return id;
 }
 boolean current(){
  if(!LiveDirectoryProtocol.liveAvailable()||APPROVED_ORIGIN.isEmpty()||!LiveDirectoryPilotConfig.permitsShared(sharedUid))return false;
  String g=google(host.getCurrentUser());return !hostUid.isEmpty()&&!sharedUid.isEmpty()&&hostUid.equals(uid(host))&&sharedUid.equals(uid(shared))&&!g.isEmpty()&&g.equals(google(shared.getCurrentUser()));
 }
 private String token(FirebaseAuth a,boolean fresh)throws Exception{
  if(!current())throw new IOException("Unavailable");
  FirebaseUser u=a.getCurrentUser();if(u==null)throw new IOException("Unavailable");
  String t=Tasks.await(u.getIdToken(fresh),10,TimeUnit.SECONDS).getToken();
  if(!current()||t==null||t.length()>12000||!t.matches("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+"))throw new IOException("Unavailable");
  return t;
 }
 private Set<String> fields(String route){
  switch(route){
   case "start":return Collections.emptySet();
   case "review":return Collections.singleton("code");
   case "receive":case "cancel":return new HashSet<>(Arrays.asList("code","receiver"));
   case "finalize":case "reject":return new HashSet<>(Arrays.asList("code","receipt"));
   default:throw new IllegalArgumentException("Unavailable");
  }
 }
 @Override public Map<String,?> post(String route,Map<String,String> fields)throws Exception{
  if(!current()||!(owner?Arrays.asList("review","finalize","reject"):Arrays.asList("start","receive","cancel")).contains(route)||!fields(route).equals(fields.keySet()))throw new IOException("Unavailable");
  for(String x:fields.values())if(x==null||!x.matches("[a-f0-9]{48}"))throw new IOException("Unavailable");
  JSONObject body=new JSONObject();HttpsURLConnection c=null;
  boolean start="start".equals(route);LiveDirectoryProtocol.Reason stage=LiveDirectoryProtocol.Reason.START_TOKEN;
  try{
   for(Map.Entry<String,String> x:fields.entrySet())body.put(x.getKey(),x.getValue());
   body.put("sharedIdToken",token(shared,!"receive".equals(route)&&!"cancel".equals(route)));
   if(owner)body.put("familyIdToken",token(host,true));
   stage=LiveDirectoryProtocol.Reason.START_TRANSPORT;long sent=android.os.SystemClock.elapsedRealtime();
   URL origin=new URL(APPROVED_ORIGIN);if(!"https".equals(origin.getProtocol())||origin.getUserInfo()!=null||origin.getQuery()!=null||origin.getRef()!=null||origin.getPort()!=-1||(!origin.getPath().isEmpty()&&!"/".equals(origin.getPath())))throw new IOException("Unavailable");
   c=(HttpsURLConnection)new URL(APPROVED_ORIGIN+"/v1/live-directory/"+route).openConnection(Proxy.NO_PROXY);
   if(!current())throw new IOException("Unavailable");
   c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(7000);c.setReadTimeout(22000);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Cache-Control","no-store");
   byte[] data=body.toString().getBytes(StandardCharsets.UTF_8);
   try{if(data.length>26000)throw new IOException("Unavailable");c.setFixedLengthStreamingMode(data.length);try(OutputStream out=c.getOutputStream()){out.write(data);}}finally{Arrays.fill(data,(byte)0);}
   int status=c.getResponseCode();
   if(!current())throw new IOException("Unavailable");
   if(status!=200)throw new LiveDirectoryProtocol.Failure(start?LiveDirectoryProtocol.Reason.START_HTTP:LiveDirectoryProtocol.Reason.REQUEST_FAILED);
   if(!PrivateReleaseDiagnostics.noStore(c.getHeaderField("Cache-Control")))throw new LiveDirectoryProtocol.Failure(start?LiveDirectoryProtocol.Reason.START_HEADERS:LiveDirectoryProtocol.Reason.REQUEST_FAILED);
   long serverDate=start?c.getHeaderFieldDate("Date",-1):-1;
   stage=LiveDirectoryProtocol.Reason.START_RESPONSE;
   byte[] reply;try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[512];int n;while((n=in.read(b))!=-1){if(out.size()+n>8192)throw new IOException("Unavailable");out.write(b,0,n);}reply=out.toByteArray();}
   if(!current())throw new IOException("Unavailable");
   Map<String,Object> result=map(new JSONObject(new String(reply,StandardCharsets.UTF_8)),0);
   if(start){
    if(!result.keySet().equals(new HashSet<>(Arrays.asList("code","receiver","expires"))))throw new LiveDirectoryProtocol.Failure(LiveDirectoryProtocol.Reason.START_RESPONSE);
    result.put("expires",LiveDirectoryProtocol.startDeadline(result.get("expires"),serverDate,sent,android.os.SystemClock.elapsedRealtime()));
   }
   return result;
  }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("Unavailable");}
  catch(LiveDirectoryProtocol.Failure e){throw e;}
  catch(Exception e){if(start)throw new LiveDirectoryProtocol.Failure(stage);throw new IOException("Unavailable");}
  finally{body.remove("sharedIdToken");body.remove("familyIdToken");if(c!=null)c.disconnect();}
 }
 private static Map<String,Object> map(JSONObject json,int depth)throws JSONException{
  if(depth>4||json.length()>16)throw new JSONException("Invalid response");
  Map<String,Object> out=new HashMap<>();Iterator<String> keys=json.keys();while(keys.hasNext()){String k=keys.next();out.put(k,value(json.get(k),depth+1));}return out;
 }
 private static Object value(Object v,int depth)throws JSONException{
  if(depth>4)throw new JSONException("Invalid response");
  if(v instanceof JSONObject)return map((JSONObject)v,depth);
  if(v instanceof JSONArray){JSONArray a=(JSONArray)v;if(a.length()>5)throw new JSONException("Invalid response");List<Object> list=new ArrayList<>();for(int i=0;i<a.length();i++)list.add(value(a.get(i),depth+1));return list;}
  if(v instanceof String||v instanceof Number||v instanceof Boolean)return v;
  throw new JSONException("Invalid response");
 }
}

