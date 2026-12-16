package com.tridev.studysaathi.data.ai;
import org.junit.Test;
import java.util.LinkedHashMap;
import java.util.Map;
import static org.junit.Assert.*;
public class PdfQuestionEvidenceTest {
    @Test public void rangesAreBoundedAndOneBased() {
        assertTrue(PdfQuestionEvidence.validRange(1,20,100));
        assertTrue(PdfQuestionEvidence.validRange(92,100,100));
        assertFalse(PdfQuestionEvidence.validRange(0,5,100));
        assertFalse(PdfQuestionEvidence.validRange(1,21,100));
        assertFalse(PdfQuestionEvidence.validRange(5,4,100));
        assertFalse(PdfQuestionEvidence.validRange(5,11,10));
    }
    @Test public void keepsActualPdfIndicesSeparateFromApprovedBookPages() {
        Map<Integer,String> pages=new LinkedHashMap<>();
        pages.put(9,"सर्वे भवन्तु सुखिनः।");
        pages.put(10,"Meaning: May everyone be happy.");
        String result=new PdfQuestionEvidence("lesson.pdf",pages).questionWithEvidence("अर्थ बताओ");
        assertTrue(result.contains("[PDF #9]"));
        assertTrue(result.contains("[PDF #10]"));
        assertFalse(result.contains("VERIFIED_BOOK_PAGE"));
    }
    @Test public void longPdfUsesBoundedRelevantExcerpts() {
        Map<Integer,String> pages=new LinkedHashMap<>();
        for(int i=1;i<=20;i++) pages.put(i,"other ".repeat(800));
        pages.put(19,"unique Sanskrit keyword पाठ");
        String result=new PdfQuestionEvidence("lessons.pdf",pages).questionWithEvidence("unique keyword");
        assertTrue(result.length()<=PdfQuestionEvidence.QUESTION_LIMIT);
        assertTrue(result.contains("[PDF #19]"));
        assertTrue(result.contains("only partly included"));
    }
    @Test public void emptyOrExcessiveQuestionDoesNotSendAttachmentWithoutEvidence() {
        Map<Integer,String> pages=new LinkedHashMap<>();
        assertEquals("",new PdfQuestionEvidence("empty.pdf",pages).questionWithEvidence("question"));
        pages.put(1,"text");
        assertEquals("",new PdfQuestionEvidence("lesson.pdf",pages).questionWithEvidence("q".repeat(4500)));
    }
}
