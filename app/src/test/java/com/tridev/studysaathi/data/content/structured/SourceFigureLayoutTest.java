package com.tridev.studysaathi.data.content.structured;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.List;

public class SourceFigureLayoutTest {
    @Test public void orderedRowsNeverOverlapOrLoseCircle() {
        List<SourceFigureLayout.Band> bands=SourceFigureLayout.rows(Arrays.asList(
                new SourceCircleRegions.Circle(100,100,40,6),
                new SourceCircleRegions.Circle(240,100,40,6),
                new SourceCircleRegions.Circle(100,240,40,6),
                new SourceCircleRegions.Circle(240,240,40,6)),600,800);
        assertEquals(2,bands.size());
        assertEquals(bands.get(0).bottom,bands.get(1).top);
        assertTrue(bands.get(0).top<60);
        assertTrue(bands.get(1).bottom>=280);
        assertEquals(2,bands.get(1).count);
    }
    @Test public void isolatedFiguresDoNotTriggerUnsafeCropping() {
        assertTrue(SourceFigureLayout.rows(Arrays.asList(
                new SourceCircleRegions.Circle(100,100,40,6),
                new SourceCircleRegions.Circle(100,240,40,6),
                new SourceCircleRegions.Circle(100,400,40,6)),600,800).isEmpty());
    }
    @Test public void blankCaptionAreaDoesNotSwallowFollowingText() {
        int[] pixels=new int[600*800];
        List<SourceFigureLayout.Band> bands=SourceFigureLayout.rows(Arrays.asList(
                new SourceCircleRegions.Circle(100,100,40,6),
                new SourceCircleRegions.Circle(240,100,40,6),
                new SourceCircleRegions.Circle(380,100,40,6)),600,800,pixels);
        assertEquals(152,bands.get(0).bottom);
    }
    @Test public void sourceCaptionBandExtendsCrop() {
        int[] pixels=new int[600*800];
        for(int y=160;y<175;y++)for(int x=60;x<540;x++)pixels[y*600+x]=0xffcba87a;
        List<SourceFigureLayout.Band> bands=SourceFigureLayout.rows(Arrays.asList(
                new SourceCircleRegions.Circle(100,100,40,6),
                new SourceCircleRegions.Circle(240,100,40,6),
                new SourceCircleRegions.Circle(380,100,40,6)),600,800,pixels);
        assertEquals(178,bands.get(0).bottom);
    }
}
