package com.tridev.studysaathi;
import com.tridev.studysaathi.BuildConfig;
import org.junit.Test;
import static org.junit.Assert.*;
public class LiveDirectoryFixtureExchangeTest {
 @Test public void approvalRequiresReceiverAndIsSingleUse()throws Exception{
  long[] now={100L};LiveDirectoryFixtureExchange f=new LiveDirectoryFixtureExchange(()->now[0],LiveDirectoryPreview.fixture());
  LiveDirectoryProtocol student=new LiveDirectoryProtocol(false,"example-family",()->true,f.student(),()->now[0]);
  LiveDirectoryProtocol owner=new LiveDirectoryProtocol(true,"example-family",()->true,f.owner(),()->now[0]);
  String code=student.start();assertFalse(student.receive());assertEquals(3,owner.review(code).size());owner.finalizeOnline();assertTrue(student.receive());assertEquals(3,student.result().size());student.close();assertEquals(!BuildConfig.DEBUG && BuildConfig.DIGITAL_STUDY_LIVE_PILOT_ENABLED,LiveDirectoryProtocol.liveAvailable());
  try{f.student().post("start",java.util.Collections.emptyMap());fail();}catch(IllegalStateException expected){}
 }
 @Test public void rejectionAndExpiryFailClosed()throws Exception{
  long[] now={100L};LiveDirectoryFixtureExchange f=new LiveDirectoryFixtureExchange(()->now[0],LiveDirectoryPreview.fixture());
  LiveDirectoryProtocol s=new LiveDirectoryProtocol(false,"example-family",()->true,f.student(),()->now[0]);
  LiveDirectoryProtocol o=new LiveDirectoryProtocol(true,"example-family",()->true,f.owner(),()->now[0]);
  o.review(s.start());o.cancelOrReject();try{s.receive();fail();}catch(IllegalStateException expected){}assertEquals(LiveDirectoryProtocol.Stage.CLOSED,s.stage());
  f=new LiveDirectoryFixtureExchange(()->now[0],LiveDirectoryPreview.fixture());s=new LiveDirectoryProtocol(false,"example-family",()->true,f.student(),()->now[0]);s.start();now[0]+=120000;
  try{s.receive();fail();}catch(IllegalStateException expected){}assertEquals(LiveDirectoryProtocol.Stage.CLOSED,s.stage());
 }
 @Test public void cancelAndWrongRoleFailClosed()throws Exception{
  LiveDirectoryFixtureExchange f=new LiveDirectoryFixtureExchange(()->100L,LiveDirectoryPreview.fixture());
  LiveDirectoryProtocol s=new LiveDirectoryProtocol(false,"example-family",()->true,f.student(),()->100L);
  String code=s.start();s.cancelOrReject();LiveDirectoryProtocol o=new LiveDirectoryProtocol(true,"example-family",()->true,f.owner(),()->100L);
  try{o.review(code);fail();}catch(IllegalStateException expected){}
 }
}
