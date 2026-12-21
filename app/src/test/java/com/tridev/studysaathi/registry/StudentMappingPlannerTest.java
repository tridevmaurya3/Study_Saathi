package com.tridev.studysaathi.registry;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
import static com.tridev.studysaathi.registry.StudentMappingPlanner.*;

public class StudentMappingPlannerTest {
    private final RegistryIdentity child = new RegistryIdentity("family-a", "child-a");
    private final LocalStudent local = new LocalStudent(7, 100);
    private final List<LocalStudent> students = Collections.singletonList(local);

    @Test public void confirmationRequired() {
        assertEquals(Result.CONFIRMATION_REQUIRED, plan("family-a", child, local, students, Collections.emptyList(), false));
        assertEquals(Result.READY, plan("family-a", child, local, students, Collections.emptyList(), true));
    }
    @Test public void repeatedMappingIsIdempotent() {
        assertEquals(Result.ALREADY_MAPPED, plan("family-a", child, local, students,
                Collections.singletonList(new Binding(child, local)), true));
    }
    @Test public void otherChildCannotReplaceExistingMapping() {
        assertEquals(Result.CONFLICT, plan("family-a", child, local, students,
                Collections.singletonList(new Binding(new RegistryIdentity("family-a", "child-b"), local)), true));
    }
    @Test public void otherFamilyCannotReuseLocalProfile() {
        assertEquals(Result.CONFLICT, plan("family-a", child, local, students,
                Collections.singletonList(new Binding(new RegistryIdentity("family-b", "child-a"), local)), true));
    }
    @Test public void foreignFamilyAndReusedLocalIdRejected() {
        assertEquals(Result.STALE_OR_FOREIGN, plan("family-b", child, local, students, Collections.emptyList(), true));
        assertEquals(Result.STALE_OR_FOREIGN, plan("family-a", child, local,
                Collections.singletonList(new LocalStudent(7, 200)), Collections.emptyList(), true));
    }
    @Test public void duplicatesFailClosed() {
        Binding binding = new Binding(child, local);
        assertEquals(Result.CONFLICT, plan("family-a", child, local, students, Arrays.asList(binding, binding), true));
    }
}
