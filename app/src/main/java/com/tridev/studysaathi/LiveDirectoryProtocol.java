package com.tridev.studysaathi;
import java.util.*;
import java.util.function.BooleanSupplier;
/** In-memory, role-bound client for the isolated online-finalization protocol.
 * No Android storage, no account mutations, no live endpoint.
 * Injected exchange is used only by tests until an approved HTTPS origin exists.
 */
public final class LiveDirectoryProtocol implements AutoCloseable {
 public interface Exchange { Map<String,?> post(String route,Map<String,String> fields) throws Exception; }
 public enum Stage { FRESH,WAITING,REVIEWED,COMPLETE,CLOSED }
 // Fixed diagnostic codes only: never expose a request, token, name or exception text.
 enum Reason { START_TOKEN,START_TRANSPORT,START_HTTP,START_HEADERS,START_RESPONSE,START_TIME,START_QR,UI_RESPONSE,REQUEST_FAILED }
 static final class Failure extends IllegalStateException {
  final Reason reason;Failure(Reason reason){super("Directory unavailable");this.reason=reason;}
 }
 static Reason reason(Exception e){return e instanceof Failure?((Failure)e).reason:Reason.REQUEST_FAILED;}
 // HTTP Date is authenticated by the pinned HTTPS origin, but rounded to whole seconds.
 // Convert to a conservative local monotonic deadline; the server still enforces its own expiry.
 static long startDeadline(Object expiry,long serverDate,long sent,long received){
  long end;
  try{
   if(!(expiry instanceof Number)||serverDate<=0||sent<0||received<sent)throw new ArithmeticException();
   long epoch=Long.parseLong(expiry.toString());
   long ttl=Math.subtractExact(epoch,serverDate);
   if(ttl<=0||ttl>125000L)throw new ArithmeticException();
   end=Math.addExact(sent,Math.min(120000L,ttl)-1000L);
   if(end<=received)throw new ArithmeticException();
  }catch(ArithmeticException|NumberFormatException e){throw new Failure(Reason.START_TIME);}
  return end;
 }
 private final Exchange exchange; private final BooleanSupplier current; private final boolean owner;
 private final String family; private final java.util.function.LongSupplier clock;
 private volatile Stage stage=Stage.FRESH;private String code,receiver,receipt;private long expires;
 private List<LiveDirectoryPreview.Row> rows=Collections.emptyList();
 public LiveDirectoryProtocol(boolean owner,String family,BooleanSupplier current,Exchange exchange,java.util.function.LongSupplier clock){
  if(family==null||!family.matches("[A-Za-z0-9_-]{1,128}")||current==null||exchange==null||clock==null)throw new IllegalArgumentException("Unavailable");
  this.owner=owner;this.family=family;this.current=current;this.exchange=exchange;this.clock=clock;
 }
 public static boolean liveAvailable(){return LiveDirectoryPilotConfig.available();}
 public Stage stage(){return stage;}
 public long remainingMillis(){return stage==Stage.WAITING?Math.max(0,Math.min(120000,expires-clock.getAsLong())):0;}
 private void require(boolean v){if(!v||stage==Stage.CLOSED||!current.getAsBoolean()){close();throw new IllegalStateException("Directory unavailable");}}
 private boolean valid(String s){return s!=null&&s.matches("[a-f0-9]{48}");}
 private Map<String,String> args(String... v){Map<String,String> m=new HashMap<>();for(int i=0;i<v.length;i+=2)m.put(v[i],v[i+1]);return m;}
 private Map<String,?> call(String route,Map<String,String> fields)throws Exception{require(stage!=Stage.CLOSED);Map<String,?> m=exchange.post(route,Collections.unmodifiableMap(fields));require(m!=null);return m;}
 private boolean exact(Map<String,?> m,String... k){return m.keySet().equals(new HashSet<>(Arrays.asList(k)));}
 private long time(Object v){if(!(v instanceof Number))return -1;try{return Long.parseLong(v.toString());}catch(Exception e){return -1;}}
 private String str(Object v){return v instanceof String?(String)v:null;}
 @SuppressWarnings("unchecked") private List<LiveDirectoryPreview.Row> preview(Object value){
  require(value instanceof Map);Map<String,?> m=(Map<String,?>)value;
  long revision=time(m.get("revision"));return LiveDirectoryPreview.parse(m,family,revision);
 }
 public String start()throws Exception{
  require(!owner&&stage==Stage.FRESH);try{Map<String,?> m=call("start",args());if(!exact(m,"code","receiver","expires"))throw new Failure(Reason.START_RESPONSE);
  code=str(m.get("code"));receiver=str(m.get("receiver"));long now=clock.getAsLong();expires=time(m.get("expires"));if(!valid(code)||!valid(receiver)||code.equals(receiver))throw new Failure(Reason.START_RESPONSE);if(expires<=now||expires-now>120000)throw new Failure(Reason.START_TIME);stage=Stage.WAITING;return code;}
  catch(Exception e){close();throw e;}
 }
 public List<LiveDirectoryPreview.Row> review(String requestCode)throws Exception{
  require(owner&&stage==Stage.FRESH&&valid(requestCode));try{Map<String,?> m=call("review",args("code",requestCode));require(exact(m,"receipt","preview"));receipt=str(m.get("receipt"));require(valid(receipt));code=requestCode;rows=preview(m.get("preview"));stage=Stage.REVIEWED;return rows;}
  catch(Exception e){close();throw e;}
 }
 public boolean receive()throws Exception{
  require(!owner&&stage==Stage.WAITING&&clock.getAsLong()<expires);
  try{Map<String,?> m=call("receive",args("code",code,"receiver",receiver));require(clock.getAsLong()<expires);
  if(exact(m,"pending")&&Boolean.TRUE.equals(m.get("pending")))return false;
  require(exact(m,"preview"));rows=preview(m.get("preview"));stage=Stage.COMPLETE;clearSecrets();return true;}
  catch(Exception e){close();throw e;}
 }
 public void finalizeOnline()throws Exception{
  require(owner&&stage==Stage.REVIEWED);
  // Failure is ambiguous. Clear local state rather than retrying an approval.
  try{Map<String,?> m=call("finalize",args("code",code,"receipt",receipt));require(exact(m,"delivered")&&Boolean.TRUE.equals(m.get("delivered")));stage=Stage.COMPLETE;clearSecrets();rows=Collections.emptyList();}
  catch(Exception e){close();throw e;}
 }
 public void cancelOrReject()throws Exception{
  try{
   require(owner?stage==Stage.REVIEWED:stage==Stage.WAITING);
   Map<String,?> m=owner?call("reject",args("code",code,"receipt",receipt)):call("cancel",args("code",code,"receiver",receiver));
   require(exact(m,"ok")&&Boolean.TRUE.equals(m.get("ok")));
  }finally{close();}
 }
 public List<LiveDirectoryPreview.Row> result(){require(!owner&&stage==Stage.COMPLETE);return rows;}
 private void clearSecrets(){code=null;receiver=null;receipt=null;expires=0;}
 public void close(){clearSecrets();rows=Collections.emptyList();stage=Stage.CLOSED;}
}

