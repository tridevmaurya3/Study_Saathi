package com.tridev.studysaathi.registry;
import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public final class StudentMappingFixtureStore {
    private final AtomicFile file;
    public StudentMappingFixtureStore(Context context,String uid){
        try{
            byte[] hash=MessageDigest.getInstance("SHA-256").digest(uid.getBytes(StandardCharsets.UTF_8));
            StringBuilder id=new StringBuilder();for(byte b:hash)id.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
            file=new AtomicFile(new File(context.getNoBackupFilesDir(),"student-mapping-fixture-v1-"+id));
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    public StudentMappingFixture load() throws IOException{
        if(!file.getBaseFile().exists()&&!new File(file.getBaseFile().getPath()+".bak").exists())return new StudentMappingFixture();
        return StudentMappingFixture.decode(new String(file.readFully(),StandardCharsets.UTF_8));
    }
    public void save(StudentMappingFixture f) throws IOException{
        FileOutputStream out=file.startWrite();
        try{out.write(f.encode().getBytes(StandardCharsets.UTF_8));file.finishWrite(out);}catch(IOException|RuntimeException e){file.failWrite(out);throw e;}
    }
}
