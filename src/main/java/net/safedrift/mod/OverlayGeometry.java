package net.safedrift.mod;

/** Coordinate math shared by native rendering/input. All coordinates are Minecraft GUI px. */
final class OverlayGeometry {
    static final float MARGIN=5f;
    record Rect(float x,float y,float w,float h) {
        boolean contains(double mx,double my){return mx>=x&&my>=y&&mx<x+w&&my<y+h;}
        boolean intersects(Rect other){return x<other.x+other.w&&x+w>other.x&&y<other.y+other.h&&y+h>other.y;}
    }
    static double fraction(double value,double fallback){return Double.isFinite(value)?Math.max(0,Math.min(1,value)):fallback;}
    static float scale(float sw,float sh,float w,float h,int percent){
        return Math.max(.01f,Math.min(Math.min((sw-2*MARGIN)/Math.max(1,w),(sh-2*MARGIN)/Math.max(1,h)),percent/100f));
    }
    static Rect place(float sw,float sh,float w,float h,double fx,double fy){
        return new Rect(Math.max(MARGIN,Math.min(sw-MARGIN-w,MARGIN+(float)fraction(fx,0)*Math.max(0,sw-2*MARGIN))),Math.max(MARGIN,Math.min(sh-MARGIN-h,MARGIN+(float)fraction(fy,.12)*Math.max(0,sh-2*MARGIN))),w,h);
    }
    static double anchor(float coordinate,float screen,float size){float room=screen-2*MARGIN;return room>0?fraction((coordinate-MARGIN)/room,0):0;}
    static Rect map(Rect logical,float originX,float originY,float scale){return new Rect(originX+logical.x*scale,originY+logical.y*scale,logical.w*scale,logical.h*scale);}
    // Avoid real container slots without changing the persisted user anchor. If no side can fit, compact the display.
    static Rect avoid(Rect panel,Rect blocker,float sw,float sh){
        if(blocker==null||!panel.intersects(blocker))return panel;
        float[][] choices={{blocker.x-panel.w-4,panel.y},{blocker.x+blocker.w+4,panel.y},{panel.x,blocker.y-panel.h-4},{panel.x,blocker.y+blocker.h+4}};
        Rect best=null;float dist=Float.POSITIVE_INFINITY;
        for(float[] c:choices){float x=Math.max(MARGIN,Math.min(sw-MARGIN-panel.w,c[0])), y=Math.max(MARGIN,Math.min(sh-MARGIN-panel.h,c[1]));Rect r=new Rect(x,y,panel.w,panel.h);
            float d=(x-panel.x)*(x-panel.x)+(y-panel.y)*(y-panel.y);if(!r.intersects(blocker)&&d<dist){best=r;dist=d;}}
        return best;
    }
}
