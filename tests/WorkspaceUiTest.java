package net.safedrift.mod;

public final class WorkspaceUiTest {
    public static void main(String[] args){
        var button=new WorkspaceButton(null,118,196,78,20,"HUD down",false,()->{});
        if(button.getX()!=118||button.getY()!=196||button.getWidth()!=78||button.getHeight()!=20)
            throw new AssertionError("Workspace button bounds are incorrect");
        if(!button.isMouseOver(120,200)||button.isMouseOver(80,30)||button.isMouseOver(200,220))
            throw new AssertionError("Workspace button hitbox is incorrect");
        if(WorkspaceLayout.scaleFor(2048,1098,1)!=3||WorkspaceLayout.scaleFor(800,600,1)!=2
           ||WorkspaceLayout.scaleFor(320,240,1)!=1||WorkspaceLayout.scaleFor(1280,720,2)!=1)
            throw new AssertionError("Workspace-only GUI scale is incorrect");
        for(int[] size:new int[][]{{2048,1098,1},{2560,1440,1},{1280,720,2},{640,360,4},{320,240,3}}){
            var layout=WorkspaceLayout.fit(size[0],size[1],size[2]);
            int w=layout.width()*layout.scale(),h=layout.height()*layout.scale();
            if(layout.x()<0||layout.y()<0||layout.x()+w>size[0]||layout.y()+h>size[1]
                    ||Math.abs(size[0]-w-2*layout.x())>1||Math.abs(size[1]-h-2*layout.y())>1)
                throw new AssertionError("Centered workspace is out of bounds");
            double mx=layout.x()+120*layout.scale(),my=layout.y()+200*layout.scale();
            if(!button.isMouseOver(layout.localX(mx),layout.localY(my)))
                throw new AssertionError("Scaled mouse hitbox is incorrect");
        }
        System.out.println("Workspace button geometry, hitbox, centered layout and scale assertions passed");
    }
}
