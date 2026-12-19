package com.tridev.studysaathi.family;
import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;
public class DigitalStudyPairingRepositoryTest {
    @Test public void opaqueIdentifierFormatAndUniqueness() {
        String first = DigitalStudyPairingRepository.newOpaqueId();
        String second = DigitalStudyPairingRepository.newOpaqueId();
        assertTrue(DigitalStudyPairingRepository.validId(first));
        assertNotEquals(first, second);
        assertFalse(DigitalStudyPairingRepository.validId("123"));
    }
    @Test public void explicitScopesAccepted() {
        assertEquals(Arrays.asList("profile", "digital_content"),
                DigitalStudyPairingRepository.validateScopes(Arrays.asList("profile", "digital_content")));
    }
    @Test(expected=IllegalArgumentException.class)
    public void privateScopeRejected() {
        DigitalStudyPairingRepository.validateScopes(Collections.singletonList("private_notes"));
    }
    @Test(expected=IllegalArgumentException.class)
    public void noScopeRejected() {
        DigitalStudyPairingRepository.validateScopes(Collections.emptyList());
    }
    @Test(expected=IllegalArgumentException.class)
    public void duplicateScopeRejected() {
        DigitalStudyPairingRepository.validateScopes(Arrays.asList("profile","profile"));
    }
}
