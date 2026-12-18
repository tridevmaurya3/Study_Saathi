package com.tridev.studysaathi.data.content.structured;
import org.junit.Test;
import static org.junit.Assert.*;
public class SourceCircleRegionsTest {
 @Test public void blankPageDoesNotInventFigures(){
  int[] blank=new int[600*700];java.util.Arrays.fill(blank,0xffffffff);
  assertEquals(0,SourceCircleRegions.detect(blank,600,700).size());
 }
 @Test public void clockEvidenceIsNotPureMath(){
  assertFalse(SourceCircleRegions.hasClockEvidence("12 12 16 9 2 + 4 = 6"));
  assertTrue(SourceCircleRegions.hasClockEvidence("एकवादनम् द्विवादनम् त्रिवादनम्"));
 }
 @Test public void mixedDiagramFallsBackToSourceWithoutDiscardingMath(){
  assertTrue(SourceCircleRegions.needsSourceVisual("See the diagram below\n12 12\n6\n9"));
  assertFalse(SourceCircleRegions.needsSourceVisual("12\n6\n9\nCalculate 3+4"));
 }
 @Test public void roundSourceFiguresHaveStableSourceOrder(){
  int w=600,h=700;int[] pixels=new int[w*h];java.util.Arrays.fill(pixels,0xffffffff);
  int[][] centers={{100,180},{300,180},{500,180},{150,360},{450,360}};
  for(int y=0;y<h;y++)for(int x=0;x<w;x++)for(int[] c:centers){
   double d=Math.hypot(x-c[0],y-c[1]);
   if(d<=45&&d>=40)pixels[y*w+x]=0xff222222;
  }
  var actual=SourceCircleRegions.detect(pixels,w,h);
  assertEquals(5,actual.size());
  for(int i=0;i<centers.length;i++){
   assertTrue(Math.abs(actual.get(i).x-centers[i][0])<10);
   assertTrue(Math.abs(actual.get(i).y-centers[i][1])<10);
  }
 }
}
