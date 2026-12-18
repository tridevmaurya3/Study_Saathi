package com.tridev.studysaathi.data.notes;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
/** Per-document authenticated encryption; raw notes or passphrase are never written to Firestore. */
public final class StudyNoteVaultCrypto {
 private StudyNoteVaultCrypto(){}
 private static final SecureRandom RNG=new SecureRandom();
 private static final int ITERATIONS=150000;
 private static byte[] key(char[] pass,byte[] salt)throws GeneralSecurityException{PBEKeySpec spec=new PBEKeySpec(pass,salt,ITERATIONS,256);try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}finally{spec.clearPassword();}}
 public static byte[] seal(char[] pass,String scope,byte[] plain)throws GeneralSecurityException{byte[] salt=new byte[16],iv=new byte[12];RNG.nextBytes(salt);RNG.nextBytes(iv);byte[] key=key(pass,salt);try{Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));c.updateAAD(scope.getBytes(StandardCharsets.UTF_8));byte[] enc=c.doFinal(plain);byte[] out=new byte[1+salt.length+iv.length+enc.length];out[0]=1;System.arraycopy(salt,0,out,1,16);System.arraycopy(iv,0,out,17,12);System.arraycopy(enc,0,out,29,enc.length);return out;}finally{Arrays.fill(key,(byte)0);}}
 public static byte[] open(char[] pass,String scope,byte[] sealed)throws GeneralSecurityException{if(sealed.length<45||sealed[0]!=1)throw new GeneralSecurityException("Unknown encrypted notes format");byte[] salt=Arrays.copyOfRange(sealed,1,17),iv=Arrays.copyOfRange(sealed,17,29),key=key(pass,salt);try{Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));c.updateAAD(scope.getBytes(StandardCharsets.UTF_8));return c.doFinal(sealed,29,sealed.length-29);}finally{Arrays.fill(key,(byte)0);}}
}
