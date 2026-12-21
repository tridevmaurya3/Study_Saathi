package com.tridev.studysaathi.registry;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static com.tridev.studysaathi.registry.LocalMappingReadiness.Result.*;

public class LocalMappingReadinessTest {
    @Test public void localCandidateDoesNotAuthorizeMapping(){
        StudentMappingPlanner.LocalStudent local=new StudentMappingPlanner.LocalStudent(7,100);
        assertEquals(AWAITING_FAMILY_VERIFICATION,LocalMappingReadiness.inspect(7,100,Collections.singletonList(local)));
        assertEquals(SELECT_STUDENT,LocalMappingReadiness.inspect(-1,-1,Collections.singletonList(local)));
        assertEquals(STALE_OR_AMBIGUOUS,LocalMappingReadiness.inspect(7,100,Collections.emptyList()));
        assertEquals(STALE_OR_AMBIGUOUS,LocalMappingReadiness.inspect(7,200,Collections.singletonList(local)));
        assertEquals(STALE_OR_AMBIGUOUS,LocalMappingReadiness.inspect(7,100,Arrays.asList(local,local)));
        assertEquals(STALE_OR_AMBIGUOUS,LocalMappingReadiness.inspect(7,100,null));
    }
}
