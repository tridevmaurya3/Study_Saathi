package com.tridev.studysaathi.data.learning;

import org.junit.Test;
import static org.junit.Assert.*;

public class SmartFlashcardLabelsTest {
    @Test public void sanskritScreenshotLabelsAreReplacedWithoutChangingContent() {
        String old = "1. वन्दना\n• फ्रंट: सर्वे भवन्तु सुखिनः।\n• बैक: सभी सुखी हों।\nपेज 1";
        assertEquals("1. वन्दना\n• मूल पाठ: सर्वे भवन्तु सुखिनः।\n• भावार्थ: सभी सुखी हों।\nपेज 1",
                SmartFlashcardLabels.normalize(old, "flashcards बनाओ", "संस्कृत", "Hinglish", ""));
    }

    @Test public void supportsMarkdownAndInlinePairsWithEnglishLabels() {
        assertEquals("- **Concept:** Gravity | **Explanation:** Attraction",
                SmartFlashcardLabels.normalize("- **Front:** Gravity | **Back:** Attraction",
                        "flashcards", "Science", "English", ""));
    }

    @Test public void preservesAiChosenLabelsAndNonFlashcardAnswers() {
        String smart = "• श्लोक: शान्तिः\n• भावार्थ: शांति";
        assertEquals(smart, SmartFlashcardLabels.normalize(smart, "flashcards", "Sanskrit", "Hindi", ""));
        String ordinary = "Front: प्रवेश द्वार\nBack: निकास";
        assertEquals(ordinary, SmartFlashcardLabels.normalize(ordinary, "Describe the building", "", "", ""));
    }

    @Test public void supportsFollowUpAndDefaultLabels() {
        assertEquals("मुख्य बिंदु: A\nव्याख्या: B",
                SmartFlashcardLabels.normalize("Front: A\nBack: B", "और दो", "", "Hindi", "Make flashcards"));
    }

    @Test public void convertsMultipleCardsButSkipsFencedCodeAndUnpairedLabels() {
        String original = "```text\nFront: literal\nBack: literal\n```\n"
                + "Front: A\nBack: B\nFront: C\nBack: D\nFront: unmatched";
        String expected = "```text\nFront: literal\nBack: literal\n```\n"
                + "घटना: A\nविवरण: B\nघटना: C\nविवरण: D\nFront: unmatched";
        assertEquals(expected, SmartFlashcardLabels.normalize(original, "flashcards", "History", "Hindi", ""));
    }

    @Test public void supportsSubjectAndContentSpecificFallback() {
        String answer = "Front: A\nBack: B";
        assertEquals("सूत्र: A\nहल: B", SmartFlashcardLabels.normalize(
                answer, "formula flashcards", "Math", "Hindi", ""));
        assertEquals("Word: A\nMeaning: B", SmartFlashcardLabels.normalize(
                answer, "vocabulary flashcards", "English", "Hinglish", ""));
        assertEquals("प्रश्न: A\nउत्तर: B", SmartFlashcardLabels.normalize(
                answer, "प्रश्न-उत्तर फ्लैश कार्ड", "Science", "Hindi", ""));
        assertEquals("मूल पाठ: A\nव्याख्या: B", SmartFlashcardLabels.normalize(
                answer, "फ्लैशकार्ड", "Hindi", "Hindi", ""));
        assertEquals("अवधारणा: A\nस्पष्टीकरण: B", SmartFlashcardLabels.normalize(
                answer, "flashcards", "विज्ञान", "Hinglish", ""));
        assertEquals("प्रश्न: A\nउत्तर: B", SmartFlashcardLabels.normalize(
                answer, "flashcards", "General Knowledge", "Hindi", ""));
    }

}
