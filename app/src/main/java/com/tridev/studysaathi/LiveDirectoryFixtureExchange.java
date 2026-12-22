package com.tridev.studysaathi;
import java.util.*;
import java.security.SecureRandom;
import java.util.function.LongSupplier;
/** Per-dialog synthetic exchange. Never uses Firebase, HTTP, device pairing or storage. */
final class LiveDirectoryFixtureExchange implements AutoCloseable {
 private final LongSupplier clock;
 private final Map<String,?> preview;
 private final SecureRandom random=new SecureRandom();
 private String code,receiver,receipt;
 private long expires;
 private boolean waiting,reviewed,delivered,closed;
 LiveDirectoryFixtureExchange(LongSupplier clock,Map<String,?> preview){
  this.clock=clock;this.preview=preview;
 }
 LiveDirectoryProtocol.Exchange owner(){return (r,a)->post(true,r,a);}
 LiveDirectoryProtocol.Exchange student(){return (r,a)->post(false,r,a);}
 private String key(){byte[] bytes=new byte[24];random.nextBytes(bytes);StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
 private Map<String,Object> map(Object... pairs){Map<String,Object> result=new HashMap<>();for(int i=0;i<pairs.length;i+=2)result.put((String)pairs[i],pairs[i+1]);return result;}
 private void require(boolean ok){if(!ok)throw new IllegalStateException("Sample request unavailable");}
 private boolean matches(Map<String,String> args,String name,String value){return value!=null&&value.equals(args.get(name));}
 private synchronized Map<String,?> post(boolean owner,String route,Map<String,String> a){
  require(!closed);
  if(!owner&&route.equals("start")){require(code==null&&a.isEmpty());code=key();receiver=key();expires=clock.getAsLong()+120000;return map("code",code,"receiver",receiver,"expires",expires);}
  require(code!=null&&clock.getAsLong()<expires&&matches(a,"code",code));
  if(owner&&route.equals("review")){require(!reviewed&&!delivered);reviewed=true;receipt=key();return map("receipt",receipt,"preview",preview);}
  if(!owner&&route.equals("receive")){require(matches(a,"receiver",receiver));if(delivered){Map<String,?> result=map("preview",preview);close();return result;}waiting=true;return map("pending",true);}
  if(owner&&route.equals("finalize")){require(reviewed&&waiting&&!delivered&&matches(a,"receipt",receipt));delivered=true;return map("delivered",true);}
  if((owner&&route.equals("reject")&&reviewed&&!delivered&&matches(a,"receipt",receipt))||(!owner&&route.equals("cancel")&&!delivered&&matches(a,"receiver",receiver))){close();return map("ok",true);}
  throw new IllegalStateException("Sample request unavailable");
 }
 public synchronized void close(){closed=true;code=null;receiver=null;receipt=null;expires=0;waiting=false;reviewed=false;delivered=false;}
}
