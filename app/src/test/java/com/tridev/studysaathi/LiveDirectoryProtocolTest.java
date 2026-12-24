package com.tridev.studysaathi;
import com.tridev.studysaathi.BuildConfig;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class LiveDirectoryProtocolTest {
 private static final String C=String.join("",Collections.nCopies(48,"a")),R=String.join("",Collections.nCopies(48,"b")),T=String.join("",Collections.nCopies(48,"c"));
 private static Map<String,Object> map(Object... v){Map<String,Object> m=new HashMap<>();for(int i=0;i<v.length;i+=2)m.put((String)v[i],v[i+1]);return m;}
 @Test public void receiverProtocolAndNoOwnerToken()throws Exception{
  int[] n={0};LiveDirectoryProtocol x=new LiveDirectoryProtocol(false,"example-family",()->true,(route,args)->{
   assertFalse(args.containsKey("familyIdToken"));
   if(route.equals("start"))return map("code",C,"receiver",R,"expires",120100L);
   assertEquals("receive",route);assertEquals(C,args.get("code"));assertEquals(R,args.get("receiver"));
   return n[0]++==0?map("pending",true):map("preview",LiveDirectoryPreview.fixture());
  },()->100L);
  assertEquals(!BuildConfig.DEBUG && BuildConfig.DIGITAL_STUDY_LIVE_PILOT_ENABLED,LiveDirectoryProtocol.liveAvailable());assertEquals(C,x.start());assertFalse(x.receive());assertTrue(x.receive());assertEquals(3,x.result().size());x.close();assertEquals(LiveDirectoryProtocol.Stage.CLOSED,x.stage());
 }
 @Test public void ownerReviewThenFinalization()throws Exception{
  LiveDirectoryProtocol x=new LiveDirectoryProtocol(true,"example-family",()->true,(route,args)->{
   if(route.equals("review"))return map("receipt",T,"preview",LiveDirectoryPreview.fixture());
   assertEquals("finalize",route);assertEquals(T,args.get("receipt"));return map("delivered",true);
  },()->100L);assertEquals(3,x.review(C).size());x.finalizeOnline();assertEquals(LiveDirectoryProtocol.Stage.COMPLETE,x.stage());
 }
 @Test public void sessionChangeAndExpiredRequestFailClosed()throws Exception{
  boolean[] alive={true};long[] now={100L};
  LiveDirectoryProtocol x=new LiveDirectoryProtocol(false,"example-family",()->alive[0],(route,args)->map("code",C,"receiver",R,"expires",120100L),()->now[0]);
  x.start();alive[0]=false;try{x.receive();fail();}catch(IllegalStateException expected){}assertEquals(LiveDirectoryProtocol.Stage.CLOSED,x.stage());
  alive[0]=true;LiveDirectoryProtocol y=new LiveDirectoryProtocol(false,"example-family",()->alive[0],(route,args)->map("code",C,"receiver",R,"expires",120100L),()->now[0]);y.start();now[0]=120100L;
  try{y.receive();fail();}catch(IllegalStateException expected){}assertEquals(LiveDirectoryProtocol.Stage.CLOSED,y.stage());
 }
 @Test public void invalidPreviewFailsClosed()throws Exception{
  LiveDirectoryProtocol x=new LiveDirectoryProtocol(true,"another-family",()->true,(route,args)->map("receipt",T,"preview",LiveDirectoryPreview.fixture()),()->100L);
  try{x.review(C);fail();}catch(IllegalArgumentException expected){}assertEquals(LiveDirectoryProtocol.Stage.CLOSED,x.stage());
 }
 @Test public void serverDateUsesMonotonicClockAndConservativeDeadline()throws Exception{
  long server=1798128908000L,sent=4000L,received=4950L;
  long deadline=LiveDirectoryProtocol.startDeadline(server+120537L,server,sent,received);
  assertEquals(123000L,deadline);
  long[] now={received};
  LiveDirectoryProtocol p=new LiveDirectoryProtocol(false,"example-family",()->true,(route,args)->map("code",C,"receiver",R,"expires",deadline),()->now[0]);
  assertEquals(C,p.start());assertEquals(118050L,p.remainingMillis());
  now[0]=deadline;try{p.receive();fail();}catch(IllegalStateException expected){}
  assertEquals(LiveDirectoryProtocol.Stage.CLOSED,p.stage());
 }
 @Test public void invalidServerTimeAndLateResponseFailClosed(){
  long[] deadlines={-1,1000,126001,120000};
  long[] received={1,1,1,120001};
  for(int i=0;i<deadlines.length;i++){
   try{LiveDirectoryProtocol.startDeadline(1000L+deadlines[i],1000L,0L,received[i]);fail();}
   catch(LiveDirectoryProtocol.Failure e){assertEquals(LiveDirectoryProtocol.Reason.START_TIME,LiveDirectoryProtocol.reason(e));}
  }
  try{LiveDirectoryProtocol.startDeadline(120000L,-1L,0L,100L);fail();}
  catch(LiveDirectoryProtocol.Failure e){assertEquals(LiveDirectoryProtocol.Reason.START_TIME,e.reason);}
 }
 @Test public void responseDiagnosticsContainOnlyFixedCodes()throws Exception{
  LiveDirectoryProtocol p=new LiveDirectoryProtocol(false,"example-family",()->true,(route,args)->map("code",C,"receiver",C,"expires",1000L),()->100L);
  try{p.start();fail();}catch(LiveDirectoryProtocol.Failure e){assertEquals(LiveDirectoryProtocol.Reason.START_RESPONSE,e.reason);}
  assertEquals(LiveDirectoryProtocol.Stage.CLOSED,p.stage());
  assertEquals(LiveDirectoryProtocol.Reason.REQUEST_FAILED,LiveDirectoryProtocol.reason(new Exception("untrusted sensitive text")));
 }
}
