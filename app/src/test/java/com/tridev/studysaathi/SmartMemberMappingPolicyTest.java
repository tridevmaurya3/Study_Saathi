package com.tridev.studysaathi;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class SmartMemberMappingPolicyTest {
    private static final String STUDENT="a".repeat(32), OTHER="b".repeat(32), LINK="c".repeat(32);
    private static final List<String> SCOPES=Arrays.asList("profile","progress");
    private static SmartMemberMappingPolicy.Binding b(String family,String child,String student) {
        return new SmartMemberMappingPolicy.Binding(family,"owner","shared","guardian",child,student,LINK);
    }
    private static SmartMemberMappingPolicy.Evidence e(SmartMemberMappingPolicy.Binding b,long rev,boolean active,boolean pointer,Collection<String> scopes) {
        return new SmartMemberMappingPolicy.Evidence(b,rev,active,true,true,true,pointer,scopes);
    }
    private static SmartMemberMappingPolicy.Mapping m() {
        SmartMemberMappingPolicy.Binding b=b("family","child",STUDENT);
        return SmartMemberMappingPolicy.approve(Collections.emptyList(),b,e(b,1,true,true,SCOPES),1,SCOPES,true,true);
    }
    private static void denied(Runnable r) {
        try { r.run(); fail(); } catch (IllegalArgumentException expected) {}
    }
    @Test public void disabledByDefaultAndExplicitScopes() {
        assertFalse(SmartMemberMappingPolicy.LIVE_ENABLED);
        SmartMemberMappingPolicy.Mapping m=m();
        assertTrue(SmartMemberMappingPolicy.maySync(m,e(m.binding,1,true,true,SCOPES),1,"progress"));
        assertFalse(SmartMemberMappingPolicy.maySync(m,e(m.binding,1,true,true,SCOPES),1,"digital_content"));
    }
    @Test public void exactRetryIsIdempotent() {
        SmartMemberMappingPolicy.Mapping m=m();
        SmartMemberMappingPolicy.Mapping retry=SmartMemberMappingPolicy.approve(Collections.singletonList(m),m.binding,e(m.binding,1,true,true,SCOPES),1,SCOPES,true,true);
        assertTrue(m==retry);
    }
    @Test public void duplicateChildAndDuplicateStudentDenied() {
        SmartMemberMappingPolicy.Mapping m=m();
        for (SmartMemberMappingPolicy.Binding b:Arrays.asList(b("family","child",OTHER),b("family","different",STUDENT))) {
            denied(()->SmartMemberMappingPolicy.approve(Collections.singletonList(m),b,e(b,1,true,true,SCOPES),1,SCOPES,true,true));
        }
    }
    @Test public void bothConsentsAndFreshExactOwnerEvidenceRequired() {
        SmartMemberMappingPolicy.Binding b=b("family","child",STUDENT);
        denied(()->SmartMemberMappingPolicy.approve(Collections.emptyList(),b,e(b,1,true,true,SCOPES),1,SCOPES,true,false));
        denied(()->SmartMemberMappingPolicy.approve(Collections.emptyList(),b,e(b,1,true,true,SCOPES),1,SCOPES,false,true));
        denied(()->SmartMemberMappingPolicy.approve(Collections.emptyList(),b,e(b,2,true,true,SCOPES),1,SCOPES,true,true));
        denied(()->SmartMemberMappingPolicy.approve(Collections.emptyList(),b,e(b("foreign","child",STUDENT),1,true,true,SCOPES),1,SCOPES,true,true));
    }
    @Test public void revocationAndRemapPreserveGeneration() {
        SmartMemberMappingPolicy.Mapping m=m();
        denied(()->SmartMemberMappingPolicy.revoke(m,2,m.binding,true));
        denied(()->SmartMemberMappingPolicy.revoke(m,1,m.binding,false));
        SmartMemberMappingPolicy.Mapping revoked=SmartMemberMappingPolicy.revoke(m,1,m.binding,true);
        assertFalse(revoked.active);
        assertEquals(2L,revoked.generation);
        assertFalse(SmartMemberMappingPolicy.maySync(revoked,e(m.binding,1,true,true,SCOPES),2,"profile"));
        SmartMemberMappingPolicy.Binding b=b("family","child",OTHER);
        SmartMemberMappingPolicy.Mapping next=SmartMemberMappingPolicy.approve(Collections.singletonList(revoked),b,e(b,2,true,true,SCOPES),2,SCOPES,true,true);
        assertEquals(3L,next.generation);
        assertEquals(STUDENT,m.binding.student);
        assertEquals(OTHER,next.binding.student);
    }
    @Test public void staleGrantPointerOrScopeFailsClosed() {
        SmartMemberMappingPolicy.Mapping m=m();
        assertFalse(SmartMemberMappingPolicy.maySync(m,e(m.binding,2,true,true,SCOPES),1,"profile"));
        assertFalse(SmartMemberMappingPolicy.maySync(m,e(m.binding,1,false,true,SCOPES),1,"profile"));
        assertFalse(SmartMemberMappingPolicy.maySync(m,e(m.binding,1,true,false,SCOPES),1,"profile"));
        assertFalse(SmartMemberMappingPolicy.maySync(m,e(m.binding,1,true,true,Collections.singletonList("profile")),1,"progress"));
        assertFalse(SmartMemberMappingPolicy.maySync(m,e(m.binding,1,true,true,SCOPES),2,"profile"));
        assertFalse(SmartMemberMappingPolicy.maySync(m,null,1,"profile"));
    }
    @Test public void unsafeIdsAndExpandedScopeDenied() {
        denied(()->b("family","bad/id",STUDENT));
        denied(()->b("family","guardian",STUDENT));
        denied(()->b("family","child","42"));
        SmartMemberMappingPolicy.Binding b=b("family","child",STUDENT);
        denied(()->SmartMemberMappingPolicy.approve(Collections.emptyList(),b,e(b,1,true,true,SCOPES),1,Arrays.asList("profile","digital_content"),true,true));
        denied(()->SmartMemberMappingPolicy.approve(Collections.emptyList(),b,e(b,1,true,true,SCOPES),1,Arrays.asList("profile","profile"),true,true));
    }
}
