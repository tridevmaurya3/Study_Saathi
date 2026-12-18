package com.tridev.studysaathi.data.content.structured;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Conservative gradient-vote detector for round printed figures. Coordinates are
 * resolved against the original page; this never infers the time or image caption. */
public final class SourceCircleRegions {
    private SourceCircleRegions() {}
    public static final class Circle {
        public final int x,y,r;
        final double score;
        Circle(int x,int y,int r,double score){this.x=x;this.y=y;this.r=r;this.score=score;}
    }
    public static boolean hasClockEvidence(String raw) {
        if(raw==null)return false;
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?iu)वादन|clock|घड़ी|घड़").matcher(raw);
        int n=0; while(m.find())if(++n>=3)return true;
        return false;
    }
    /** Generic picture-heavy page fallback. Never delete numbers or equations: if
     * spatial association is uncertain, render the complete original source instead. */
    public static boolean needsSourceVisual(String raw) {
        if(hasClockEvidence(raw))return true;
        if(raw==null||!raw.matches("(?isu).*(?:चित्र|आरेख|मानचित्र|ग्राफ|diagram|illustration|figure|chart|graph|map).*"))return false;
        int fragments=0;
        for(String line:raw.split("\\R"))if(line.trim().matches("[0-9०-९\\s()|.,'–-]{1,40}"))if(++fragments>=3)return true;
        return false;
    }
    /** Input is RGB/ARGB at roughly 600px width; returns candidates in source row order. */
    public static List<Circle> detect(int[] pixels,int w,int h) {
        if(w<200||w>800||h<200||h>1600||pixels.length!=w*h)return java.util.Collections.emptyList();
        double[] v=new double[w*h];
        for(int i=0;i<v.length;i++) {int p=pixels[i];v[i]=.299*((p>>16)&255)+.587*((p>>8)&255)+.114*(p&255);}
        v=blur(v,w,h,.8);
        int[] ex=new int[v.length],ey=new int[v.length];double[] dx=new double[v.length],dy=new double[v.length];int count=0;
        for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++){
            int i=y*w+x;
            double gx=v[i-w+1]+2*v[i+1]+v[i+w+1]-v[i-w-1]-2*v[i-1]-v[i+w-1];
            double gy=v[i+w-1]+2*v[i+w]+v[i+w+1]-v[i-w-1]-2*v[i-w]-v[i-w+1];
            double m=Math.hypot(gx,gy);
            if(m>85){ex[count]=x;ey[count]=y;dx[count]=gx/m;dy[count]=gy/m;count++;}
        }
        List<Circle> candidates=new ArrayList<>();
        for(int radius=Math.max(12,(int)(w*.05));radius<=w*.111;radius+=2){
            double[] votes=new double[w*h];
            for(int i=0;i<count;i++)for(int sign=-1;sign<=1;sign+=2){
                int x=(int)Math.round(ex[i]+sign*radius*dx[i]),y=(int)Math.round(ey[i]+sign*radius*dy[i]);
                if(x>=0&&x<w&&y>=0&&y<h)votes[y*w+x]++;
            }
            votes=blur(votes,w,h,1.2);
            for(int y=radius;y<h-radius;y++)for(int x=radius;x<w-radius;x++){
                double val=votes[y*w+x];if(val<3.5)continue;
                boolean peak=true;
                for(int yy=y-5;yy<=y+5&&peak;yy++)for(int xx=x-5;xx<=x+5;xx++)if(votes[yy*w+xx]>val){peak=false;break;}
                if(peak)candidates.add(new Circle(x,y,radius,val));
            }
        }
        candidates.sort(Comparator.comparingDouble((Circle c)->c.score).reversed());
        List<Circle> keep=new ArrayList<>();
        double distance=w*.06;
        for(Circle c:candidates){
            boolean overlaps=false;
            for(Circle prior:keep)if(Math.hypot(c.x-prior.x,c.y-prior.y)<distance){overlaps=true;break;}
            if(!overlaps)keep.add(c);
            if(keep.size()>36)return java.util.Collections.emptyList();
        }
        if(keep.size()<3)return java.util.Collections.emptyList();
        keep.sort(Comparator.comparingInt(c->c.y));
        List<Circle> ordered=new ArrayList<>();
        for(int i=0;i<keep.size();){
            int j=i+1;
            while(j<keep.size()&&keep.get(j).y-keep.get(i).y<w*.055)j++;
            List<Circle> row=new ArrayList<>(keep.subList(i,j));row.sort(Comparator.comparingInt(c->c.x));
            ordered.addAll(row);i=j;
        }
        return ordered;
    }
    private static double[] blur(double[] source,int w,int h,double sigma){
        int n=(int)(4*sigma+.5);double[] k=new double[2*n+1];double total=0;
        for(int j=-n;j<=n;j++){double x=Math.exp(-j*j/(2*sigma*sigma));k[j+n]=x;total+=x;}
        for(int i=0;i<k.length;i++)k[i]/=total;
        double[] a=new double[source.length],b=new double[source.length];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){double sum=0;for(int j=-n;j<=n;j++)sum+=source[y*w+Math.max(0,Math.min(w-1,x+j))]*k[j+n];a[y*w+x]=sum;}
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){double sum=0;for(int j=-n;j<=n;j++)sum+=a[Math.max(0,Math.min(h-1,y+j))*w+x]*k[j+n];b[y*w+x]=sum;}
        return b;
    }
}
