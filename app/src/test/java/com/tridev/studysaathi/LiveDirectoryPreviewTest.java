package com.tridev.studysaathi;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class LiveDirectoryPreviewTest {
 @Test public void defaultDisabledAndValidReadOnly(){assertFalse(LiveDirectoryPreview.LIVE_ENABLED);assertEquals(3,LiveDirectoryPreview.parse(LiveDirectoryPreview.fixture(),"example-family",1).size());}
 private void reject(Map<String,Object> m,String f,long r){try{LiveDirectoryPreview.parse(m,f,r);fail("must reject");}catch(IllegalArgumentException expected){}}
 @Test public void rejectsWrongScopeAndAdditionalFields(){Map<String,Object> m=LiveDirectoryPreview.fixture();reject(m,"other",1);reject(m,"example-family",2);m.put("sharingGranted",true);reject(m,"example-family",1);m=LiveDirectoryPreview.fixture();m.put("token","leak");reject(m,"example-family",1);}
 @Test public void rejectsDuplicateAndPrivateFields(){Map<String,Object> m=LiveDirectoryPreview.fixture();List<Map<String,String>> rows=(List<Map<String,String>>)m.get("rows");rows.get(1).put("profileId","g");reject(m,"example-family",1);m=LiveDirectoryPreview.fixture();rows=(List<Map<String,String>>)m.get("rows");rows.get(1).put("phone","private");reject(m,"example-family",1);}
}
