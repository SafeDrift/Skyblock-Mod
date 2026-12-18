package net.safedrift.mod;

/** A centered workspace in Minecraft GUI coordinates, without changing the game's GUI scale. */
record WorkspaceLayout(int x,int y,int width,int height,int scale) {
    static int scaleFor(int width,int height,int minecraftScale) {
        if(minecraftScale!=1)return 1;
        if(width>=1500 && height>=900)return 3;
        if(width>=640 && height>=480)return 2;
        return 1;
    }
    static WorkspaceLayout fit(int width,int height,int minecraftScale) {
        int scale=scaleFor(width,height,minecraftScale);
        int availableW=width/scale,availableH=height/scale;
        // Keep a comfortable frame around the game at normal sizes and preserve space on small screens.
        int paddingX=availableW>=400?Math.max(8,availableW/22):5;
        int paddingY=availableH>=270?Math.max(8,availableH/26):4;
        int w=Math.min(1050,Math.max(1,availableW-paddingX*2));
        int h=Math.min(680,Math.max(1,availableH-paddingY*2));
        return new WorkspaceLayout((width-w*scale)/2,(height-h*scale)/2,w,h,scale);
    }
    double localX(double raw){return (raw-x)/scale;}
    double localY(double raw){return (raw-y)/scale;}
}
