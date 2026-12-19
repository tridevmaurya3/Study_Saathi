package com.tridev.studysaathi.data.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class FactualAccuracyGuardTest {
    @Test public void screenshotContradictionsRejectedInBothLanguages() {
        assertTrue(FactualAccuracyGuard.conflicts("कुछ जीव जैसे कि शेर, बाघ, हाथी और अन्य जानवर केवल मांस खाते हैं और इन्हें कार्निवोर कहा जाता है।"));
        assertTrue(FactualAccuracyGuard.conflicts("कार्निवोर के उदाहरण हैं शेर, बाघ, हाथी और अन्य जानवर।"));
        assertTrue(FactualAccuracyGuard.conflicts("Elephants are omnivores."));
        assertTrue(FactualAccuracyGuard.conflicts("Cats are herbivores."));
        assertFalse(FactualAccuracyGuard.conflicts("Elephants are herbivores. Tigers are carnivores. Humans are omnivores."));
        assertFalse(FactualAccuracyGuard.conflicts("Elephants are not carnivores."));
        assertFalse(FactualAccuracyGuard.conflicts("Are elephants carnivores?"));
    }
    @Test public void oldLessonPreservesUnaffectedContent() {
        String raw="हरे पौधे अपना भोजन बनाते हैं। हाथी मांसाहारी है।";
        String shown=FactualAccuracyGuard.safeLessonSection(raw,true);
        assertTrue(shown.contains("हरे पौधे अपना भोजन बनाते हैं"));
        assertTrue(shown.contains("शाकाहारी"));
        assertFalse(shown.contains("हाथी मांसाहारी है"));
        assertEquals("हाथी शाकाहारी है।",FactualAccuracyGuard.safeLessonSection("हाथी शाकाहारी है।",true));
    }
    @Test public void onlyCorrectExamKeyIsChecked() {
        assertTrue(FactualAccuracyGuard.invalidExamAnswer("Which animal is a carnivore?","Elephant","", "mcq"));
        assertFalse(FactualAccuracyGuard.invalidExamAnswer("Which animal is a herbivore?","Elephant","Elephants eat plants.", "mcq"));
        assertTrue(FactualAccuracyGuard.invalidExamAnswer("Elephants are carnivores.","True","", "truefalse"));
        assertFalse(FactualAccuracyGuard.invalidExamAnswer("Elephants are carnivores.","False","Elephants are herbivores.", "truefalse"));
    }
}
