package com.tridev.studysaathi.data.content.structured;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Spatial partition for confidently detected rows of round figures.
 * Coordinates are in detector pixels; original source pixels remain authoritative.
 * Text before/after the figure region is independently recognized, never inferred
 * from dial digits. No subject-wide numeric filtering is performed. */
public final class SourceFigureLayout {
    private SourceFigureLayout() {}
    public static final class Band {
        public final int top, bottom, count;
        Band(int top, int bottom, int count) { this.top=top; this.bottom=bottom; this.count=count; }
    }
    public static List<Band> rows(List<SourceCircleRegions.Circle> circles, int w, int h) {
        return rows(circles,w,h,null);
    }
    public static List<Band> rows(List<SourceCircleRegions.Circle> circles, int w, int h, int[] pixels) {
        if (circles.size()<3 || w<=0 || h<=0) return Collections.emptyList();
        List<int[]> geometry=new ArrayList<>();
        for(int i=0;i<circles.size();) {
            int j=i+1, top=circles.get(i).y-circles.get(i).r, bottom=circles.get(i).y+circles.get(i).r;
            while(j<circles.size() && Math.abs(circles.get(j).y-circles.get(i).y)<w*.055) {
                top=Math.min(top,circles.get(j).y-circles.get(j).r);
                bottom=Math.max(bottom,circles.get(j).y+circles.get(j).r);j++;
            }
            if(j-i<2) return Collections.emptyList(); // isolated detections are ambiguous
            geometry.add(new int[]{top,bottom,j-i});i=j;
        }
        List<Band> out=new ArrayList<>();
        int start=Math.max(0,geometry.get(0)[0]-Math.round(w*.028f));
        for(int i=0;i<geometry.size();i++) {
            int[] g=geometry.get(i);
            int end;
            if(i+1<geometry.size()) {
                int next=geometry.get(i+1)[0];
                if(next<=g[1]+4) return Collections.emptyList();
                // Keep captions beneath this row up to the next circular figure.
                end=next-Math.max(3,Math.round(w*.019f));
                int captionEnd=captionBoundary(g[1],w,h,pixels);
                if(captionEnd>g[1]+Math.round(w*.025f))end=Math.max(end,Math.min(next-3,captionEnd));
            } else {
                // Caption area below the last circle; leave the remaining source
                // region intact for separate OCR or original-pixel fallback.
                end=captionBoundary(g[1],w,h,pixels);
            }
            if(end<=start || end<g[1]) return Collections.emptyList();
            out.add(new Band(start,end,g[2]));start=end;
        }
        return out;
    }
    private static int captionBoundary(int bottom,int w,int h,int[] pixels) {
        int close=Math.min(h,bottom+Math.round(w*.020f));
        int far=Math.min(h,bottom+Math.round(w*.073f));
        if(pixels==null || pixels.length!=w*h)return far;
        // A continuous shaded caption band often lies below printed figures.
        // Only extend it if actual pixels support it; never consume following prose by default.
        int lastBand=-1,run=0;
        for(int y=close;y<far;y++){
            int warm=0;
            for(int x=w/12;x<w*11/12;x++){
                int p=pixels[y*w+x],r=(p>>16)&255,g=(p>>8)&255,b=p&255;
                if(r>=120 && r-g>=8 && g-b>=7 && r-b>=24)warm++;
            }
            if(warm>w*.42){run++;if(run>=3)lastBand=y;}else run=0;
        }
        return lastBand<0?close:Math.min(h,lastBand+4);
    }
}
