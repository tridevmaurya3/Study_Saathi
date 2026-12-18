package com.tridev.studysaathi.data.content.structured;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
public class ExerciseLayoutTest {
 @Test public void originalScheduleBecomesTwoColumnTable(){
  String s=ExerciseLayout.format(Arrays.asList("3. समय-सारिणी देखकर रिक्त स्थान भरिए।",
   "समय-सारिणी : (क) भजनम् 6:00 a.m.","(ख) संस्कृत समाचारः 7:15 a.m.",
   "(ग) हिन्दी समाचारः - 8:30 p.m.","(घ) आङ्ग्लभाषा समाचारः 8:45 p.m.",
   "वाक्य : (क) भजनम् प्रातः ____ प्रसार्यते।"));
  assertTrue(s.contains("(क) भजनम्\t6:00 a.m."));
  assertTrue(s.contains("(घ) आङ्ग्लभाषा समाचारः\t8:45 p.m."));
  assertTrue(s.contains("____"));
  assertEquals(1L,StructuredOcr.parse(s).blocks.stream().filter(b->b.kind==StructuredOcr.Kind.TABLE).count());
 }
 @Test public void arbitraryNumbersAndEquationsArePreserved(){
  String s=ExerciseLayout.format(Arrays.asList("1. Solve 12 + 8 = ____","12","2. 5 × 7 = ____","(a) 35","(b) 42"));
  assertTrue(s.contains("12 + 8")); assertTrue(s.contains("\n\n12\n\n"));assertTrue(s.contains("5 × 7"));assertTrue(s.contains("(b) 42"));
 }
 @Test public void exactAdjacentDuplicateOnly(){
  String s=ExerciseLayout.format(Arrays.asList("Q1. What is light?","Q1. What is light?","Q2. What is sound?","Q1. What is light?"));
  assertEquals("Q1. What is light?\n\nQ2. What is sound?\n\nQ1. What is light?",s);
 }
 @Test public void wrapsQuestionWithoutMergingSubquestionsOrNumbers(){
  var entries=ExerciseLayout.sourceEntries("1. Describe the different types of\nplants found in the forest.\n(a) Trees\n(b) Shrubs\n12");
  assertEquals(4,entries.size());
  assertEquals("1. Describe the different types of plants found in the forest.",entries.get(0));
  assertEquals("12",entries.get(3));
 }
 @Test public void noSyntheticClockHandsInExport(){
  String s=StructuredOcr.html("12 12 12 1 2 3\nएकवादनम् द्विवादनम् त्रिवादनम्");
  assertFalse(s.contains("<svg"));assertTrue(s.contains("Unverified OCR clock captions"));
 }
}
