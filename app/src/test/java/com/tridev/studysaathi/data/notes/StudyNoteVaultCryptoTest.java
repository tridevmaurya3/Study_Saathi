package com.tridev.studysaathi.data.notes;
import org.junit.Test;
import static org.junit.Assert.*;
import java.nio.charset.StandardCharsets;
public class StudyNoteVaultCryptoTest{
 @Test public void roundTrip() throws Exception {char[] p="correct secret".toCharArray();byte[] a=StudyNoteVaultCrypto.seal(p,"uid/profile","संस्कृत Notes".getBytes(StandardCharsets.UTF_8));assertEquals("संस्कृत Notes",new String(StudyNoteVaultCrypto.open(p,"uid/profile",a),StandardCharsets.UTF_8));}
 @Test public void wrongPasswordRejected() throws Exception{byte[] a=StudyNoteVaultCrypto.seal("secret123".toCharArray(),"a",new byte[]{1});boolean fail=false;try{StudyNoteVaultCrypto.open("bad12345".toCharArray(),"a",a);}catch(Exception e){fail=true;}assertTrue(fail);}
 @Test public void wrongScopeRejected() throws Exception {byte[] a=StudyNoteVaultCrypto.seal("secret123".toCharArray(),"a",new byte[]{1});boolean fail=false;try{StudyNoteVaultCrypto.open("secret123".toCharArray(),"b",a);}catch(Exception e){fail=true;}assertTrue(fail);}
 @Test public void tamperingRejected() throws Exception {byte[] a=StudyNoteVaultCrypto.seal("secret123".toCharArray(),"a",new byte[]{1});a[a.length-1]^=1;boolean fail=false;try{StudyNoteVaultCrypto.open("secret123".toCharArray(),"a",a);}catch(Exception e){fail=true;}assertTrue(fail);}
}
