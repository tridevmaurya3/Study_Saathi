package com.tridev.studysaathi.data.content.scanner;

import com.tridev.studysaathi.data.content.structured.StructuredOcr;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class LayoutAwareOcrTest {
    private static OcrReadingOrder.Span at(String s,int x,int y,int w) {
        return new OcrReadingOrder.Span(s,x,y,x+w,y+18);
    }
    @Test public void alphabetRowsStayHorizontal() {
        List<OcrReadingOrder.Span> words = new ArrayList<>();
        String[][] rows = {{"क वर्ग","क","ख","ग","घ","ङ"},{"च वर्ग","च","छ","ज","झ","ञ"},
                {"ट वर्ग","ट","ठ","ड","ढ","ण"},{"त वर्ग","त","थ","द","ध","न"},
                {"प वर्ग","प","फ","ब","भ","म"}};
        for (int i=0;i<rows.length;i++) for(int j=0;j<rows[i].length;j++)
            words.add(at(rows[i][j],j*90, i*35, j==0?55:15));
        Collections.reverse(words);
        String result=OcrReadingOrder.combine(Collections.emptyList(),words,false);
        StructuredOcr.Document doc=StructuredOcr.parse(result);
        assertEquals(1,doc.blocks.size()); assertEquals(StructuredOcr.Kind.TABLE,doc.blocks.get(0).kind);
        assertEquals(5,doc.blocks.get(0).rows.size());
        assertEquals("ढ",doc.blocks.get(0).rows.get(2).get(4));
    }
    @Test public void mixedRomanPairsAndIncompleteLastRow() {
        List<OcrReadingOrder.Span> dev=new ArrayList<>(),lat=new ArrayList<>();
        String[][] d={{"अ","आ","इ","ई","उ"},{"ऊ","ऋ","ॠ","लृ","ए"},{"ऐ","ओ","औ","अं","अः"},{"श्","ष्","स्"}};
        String[][] l={{"a","ā","i","ī","u"},{"ū","ṛ","ṝ","ḷ","e"},{"ai","o","au","aṁ","aḥ"},{"ś","ṣ","s"}};
        for(int i=0;i<d.length;i++)for(int j=0;j<d[i].length;j++){
            int x=j*110,y=i*38;
            dev.add(at(d[i][j],x,y,18)); lat.add(at("—",x+22,y,10)); lat.add(at(l[i][j],x+36,y,20));
        }
        String raw=OcrReadingOrder.combine(lat,dev,false);
        StructuredOcr.Block table=StructuredOcr.parse(raw).blocks.get(0);
        assertEquals(StructuredOcr.Kind.TABLE,table.kind);
        assertEquals(4,table.rows.size()); assertEquals("आ — ā",table.rows.get(0).get(1));
        assertEquals("",table.rows.get(3).get(4));
    }
    @Test public void sameRowProseDoesNotBecomeVertical() {
        List<OcrReadingOrder.Span> lat=List.of(at("Science",0,0,55),at("is",61,0,15),at("useful.",82,0,60));
        assertEquals("Science is useful.",OcrReadingOrder.combine(lat,Collections.emptyList(),false));
    }
    @Test public void blankExplicitColumnsAndHeading() {
        String raw="VII. संज्ञा व सर्वनाम : एक परिचय\nनाम\tअर्थ\tलिङ्ग\nएतत्\tयह\tपुंल्लिङ्ग\n\t\tस्त्रीलिङ्ग\n";
        // Two nonempty values are required for an inferred row; a lone cell remains visible as text.
        StructuredOcr.Document doc=StructuredOcr.parse(raw);
        assertEquals(raw,doc.raw);
        assertEquals(StructuredOcr.Kind.HEADING,doc.blocks.get(0).kind);
        assertEquals(StructuredOcr.Kind.TABLE,doc.blocks.get(1).kind);
    }
    @Test public void explicitMissingCellsDoNotShiftColumns() {
        String raw="नाम\tअर्थ\tलिङ्ग\tएकवचनम्\nएतत्\tयह\tपुंल्लिङ्ग\tएषः\n\t\tस्त्रीलिङ्ग\tएषा";
        StructuredOcr.Block table=StructuredOcr.parse(raw).blocks.get(0);
        assertEquals(3,table.rows.size()); assertEquals("",table.rows.get(2).get(0)); assertEquals("एषा",table.rows.get(2).get(3));
    }
    @Test public void englishScienceTableUsesSameEngine() {
        List<OcrReadingOrder.Span> spans = new ArrayList<>();
        String[][] rows = {{"Material","State","Example"},{"Water","Liquid","River"},{"Oxygen","Gas","Air"}};
        for(int i=0;i<rows.length;i++)for(int j=0;j<rows[i].length;j++)
            spans.add(at(rows[i][j],100*j,34*i,50));
        StructuredOcr.Block block = StructuredOcr.parse(OcrReadingOrder.combine(spans,Collections.emptyList(),false)).blocks.get(0);
        assertEquals(StructuredOcr.Kind.TABLE,block.kind);
        assertEquals("Liquid",block.rows.get(1).get(1));
    }
    @Test public void bilingualTitleKeepsVisibleText() {
        String raw = "I. संस्कृत-वर्णमाला (Sanskrit Alphabet)\nअभ्यास-कार्य";
        StructuredOcr.Document doc=StructuredOcr.parse(raw);
        assertEquals(2,doc.blocks.size());
        for(StructuredOcr.Block b:doc.blocks) assertEquals(StructuredOcr.Kind.HEADING,b.kind);
        assertEquals(raw,doc.raw);
    }
    @Test public void mixedNativePassKeepsRecognizedRomanWords() {
        List<OcrReadingOrder.Span> dev=List.of(at("बालक",0,0,50),at("boy",60,0,30));
        List<OcrReadingOrder.Span> lat=List.of(at("hoy",60,0,30));
        assertEquals("बालक boy",OcrReadingOrder.combine(lat,dev,false));
    }
    @Test public void mergedWordAndTrailingMarginPreserveFiveRows() {
        List<OcrReadingOrder.Span> spans = new ArrayList<>();
        String[][] values = {{"क","ख","ग","घ","ङ"},{"च","छ","ज झ","","ञ"},
                {"ट","ठ","ड","ढ","ण"},{"त","थ","द","ध","न"},{"प","फ","ब भ","","म"}};
        for(int i=0;i<values.length;i++)for(int j=0;j<values[i].length;j++){
            String value=values[i][j]; if(value.isEmpty())continue;
            spans.add(at(value,j*90,i*40,value.contains(" ")?108:18));
        }
        spans.add(at("|",600,160,4));
        StructuredOcr.Document doc = StructuredOcr.parse(OcrReadingOrder.combine(Collections.emptyList(),spans,false));
        StructuredOcr.Block table=doc.blocks.get(0);
        assertEquals(StructuredOcr.Kind.TABLE,table.kind);
        assertEquals(5,table.rows.size());
        assertEquals("ज झ",table.rows.get(1).get(2));
        assertEquals("",table.rows.get(1).get(3));
        assertEquals("म |",table.rows.get(4).get(4));
    }
    @Test public void oldAlignedTextCanBePresentedWithoutRereading() {
        String raw="पुराना पाठ\nक वर्ग  क  ख  ग  घ  ङ\nच वर्ग  च  छ  ज  झ  ञ\nट वर्ग  ट  ठ  ड  ढ  ण";
        StructuredOcr.Document doc=StructuredOcr.parse(raw);
        assertEquals(raw,doc.raw);
        assertEquals(StructuredOcr.Kind.TABLE,doc.blocks.get(1).kind);
        assertEquals("घ",doc.blocks.get(1).rows.get(0).get(4));
    }
    @Test public void isolatedOldTextIsNotRearrangedWithoutEvidence() {
        String raw="क वर्ग क\nख\nग घ\nड";
        StructuredOcr.Document doc=StructuredOcr.parse(raw);
        assertEquals(raw,doc.raw);
        assertTrue(doc.blocks.stream().noneMatch(b->b.kind==StructuredOcr.Kind.TABLE));
    }
    @Test public void paragraphIndentAndGapArePreserved() {
        List<OcrReadingOrder.Span> words = List.of(
                at("First sentence continues.",0,0,160),
                at("A new paragraph begins here.",50,30,170),
                at("and continues on this line.",0,53,160));
        String raw = OcrReadingOrder.combine(words, Collections.emptyList(), false);
        assertTrue(raw.contains("continues.\n\nA new"));
        assertEquals(2, StructuredOcr.parse(raw).blocks.size());
    }
}
