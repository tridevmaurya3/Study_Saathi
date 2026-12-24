package com.tridev.studysaathi;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class MappingReviewFlowTest {
    private final SmartMemberMappingPolicy.Binding b=new SmartMemberMappingPolicy.Binding("family","owner","shared","guardian","child","aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb");
    private final List<String> scopes=Arrays.asList("profile","progress");
    private MappingReviewFlow reviewed(){
        MappingReviewFlow f=new MappingReviewFlow(true);f.review(b,scopes,1,10000,1000);return f;
    }
    @Test public void disabledCannotReviewOrSync(){MappingReviewFlow f=new MappingReviewFlow(false);f.review(b,scopes,1,10000,1000);assertEquals(MappingReviewFlow.Stage.DISABLED,f.stage());assertFalse(f.confirm(true,1000));assertFalse(f.mayShowSync());}
    @Test public void explicitConsentAndExactServerAck(){MappingReviewFlow f=reviewed();assertTrue(f.mayConfirm(2000));assertTrue(f.confirm(true,2000));assertFalse(f.mayShowSync());f.serverApproved(b,scopes,1,1);assertTrue(f.mayShowSync());}
    @Test public void expiredOrDeclinedNeverMaps(){MappingReviewFlow f=reviewed();assertFalse(f.confirm(true,10000));assertFalse(f.mayShowSync());f=reviewed();assertFalse(f.confirm(false,2000));assertFalse(f.mayShowSync());}
    @Test public void wrongScopeRevisionOrBindingNeverMaps(){MappingReviewFlow f=reviewed();f.confirm(true,2000);f.serverApproved(b,Collections.singletonList("profile"),1,1);assertFalse(f.mayShowSync());f=reviewed();f.confirm(true,2000);f.serverApproved(b,scopes,2,1);assertFalse(f.mayShowSync());f=reviewed();f.confirm(true,2000);f.serverApproved(null,scopes,1,1);assertFalse(f.mayShowSync());}
    @Test public void revokeAndSessionChangeClearUi(){MappingReviewFlow f=reviewed();f.confirm(true,2000);f.serverApproved(b,scopes,1,1);f.revoked(2);assertEquals(MappingReviewFlow.Stage.REVOKED,f.stage());assertFalse(f.mayShowSync());f=reviewed();f.sessionChanged();assertEquals(MappingReviewFlow.Stage.UNAVAILABLE,f.stage());assertFalse(f.mayConfirm(2000));}
}
