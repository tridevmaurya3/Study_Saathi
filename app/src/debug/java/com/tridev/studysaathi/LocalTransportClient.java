package com.tridev.studysaathi;

import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Debug source-set only. Fixed USB-forwarded loopback endpoint, synthetic credentials only. */
final class LocalTransportClient {
    private static final String ROOT="http://127.0.0.1:8787/v1/isolated/";
    static boolean valid(String s){return s!=null&&s.matches("[a-f0-9]{48}");}
    static JSONObject args(String secret,String... values)throws JSONException{
        if(!valid(secret)||values.length%2!=0)throw new JSONException("Invalid synthetic key");
        JSONObject o=new JSONObject().put("secret",secret);
        for(int i=0;i<values.length;i+=2){if(!valid(values[i+1]))throw new JSONException("Invalid capability");o.put(values[i],values[i+1]);}
        return o;
    }
    static JSONObject call(String route,JSONObject request)throws Exception{
        if(!Arrays.asList("start","receive","cancel","review","approve","reject").contains(route))throw new IOException("Invalid route");
        HttpURLConnection c=(HttpURLConnection)new URL(ROOT+route).openConnection(java.net.Proxy.NO_PROXY);
        try{
            c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(4000);c.setReadTimeout(20000);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Cache-Control","no-store");
            byte[] bytes=request.toString().getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(bytes.length);try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            int status=c.getResponseCode();if(status!=200)throw new IOException("Request unavailable ("+status+")");
            if(!"no-store".equals(c.getHeaderField("Cache-Control")))throw new IOException("Invalid response");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[512];int n;while((n=in.read(b))!=-1){if(out.size()+n>8192)throw new IOException("Oversize response");out.write(b,0,n);}
                return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{c.disconnect();}
    }
    static List<String[]> rows(JSONObject preview)throws JSONException{
        if(preview.length()!=6||!Integer.valueOf(1).equals(preview.get("version"))||!Boolean.FALSE.equals(preview.get("sharingGranted"))||!Boolean.FALSE.equals(preview.get("profileMappingGranted"))||!"demo-family".equals(preview.get("familyId"))||!"GUARDIAN".equals(preview.get("memberRole")))throw new JSONException("Unsafe preview");
        JSONArray arr=preview.getJSONArray("rows");if(arr.length()<2||arr.length()>5)throw new JSONException("Invalid rows");
        Set<String> ids=new HashSet<>();List<String[]> out=new ArrayList<>();int guardians=0;
        for(int i=0;i<arr.length();i++){JSONObject r=arr.getJSONObject(i);Object rawId=r.get("profileId"),rawName=r.get("name"),rawRole=r.get("relationship");if(!(rawId instanceof String)||!(rawName instanceof String)||!(rawRole instanceof String))throw new JSONException("Invalid row types");String id=(String)rawId,name=(String)rawName,role=(String)rawRole;
            if(r.length()!=3||!id.matches("demo-[a-z0-9-]{1,40}")||!ids.add(id)||name.length()<1||name.length()>100||!name.equals(name.trim())||name.matches("(?s).*[\\p{Cntrl}].*")||!(role.equals("GUARDIAN")||role.equals("CHILD")))throw new JSONException("Invalid row");
            if(role.equals("GUARDIAN"))guardians++;out.add(new String[]{role,name});
        }
        if(guardians!=1)throw new JSONException("Invalid guardian count");return out;
    }
}
