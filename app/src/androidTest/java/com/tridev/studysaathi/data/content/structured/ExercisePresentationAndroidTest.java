package com.tridev.studysaathi.data.content.structured;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class ExercisePresentationAndroidTest {
 @Test public void legacyOcrDoesNotLeakMetadata(){
   String json="[{\"question\":\"(क) भजनम् 6:00 a.m.\",\"question_hindi\":\"(क) भजनम् 6:00 a.m.\",\"source\":\"BOOK_PAGE_OCR\"},{\"question\":\"(ख) संस्कृत समाचारः 7:15 a.m.\"}]";
   String display=ExercisePresentation.display(json);
   assertTrue(display.contains("भजनम्\t6:00 a.m."));
   assertTrue(display.contains("समाचारः\t7:15 a.m."));
   assertFalse(display.contains("BOOK_PAGE_OCR"));
   assertFalse(display.contains("question_hindi"));
 }
 @Test public void malformedJsonIsNotShown(){
   assertFalse(ExercisePresentation.display("[{\"question\":").contains("question"));
 }
 @Test public void typedChoicesRetainOrder(){
   String value=ExercisePresentation.display("{\"question\":\"Choose the correct answer\",\"options\":[\"(a) 12\",\"(b) 18\"]}");
   assertTrue(value.indexOf("(a) 12")<value.indexOf("(b) 18"));
 }
}
