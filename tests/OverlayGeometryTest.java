package net.safedrift.mod;
import com.mojang.blaze3d.platform.InputConstants;
public final class OverlayGeometryTest {
 public static void main(String[] args){
    assert InputConstants.MOUSE_BUTTON_LEFT==1; // Minecraft 26.3 SDL, regression for every v0.1.9 overlay button.
    for(float width:new float[]{320,480,640,960,1280})for(float height:new float[]{180,270,360,720})for(int setting:new int[]{65,100,140}){
        float s=OverlayGeometry.scale(width,height,202,395,setting);
        var panel=OverlayGeometry.place(width,height,202*s,395*s,.99,.99);
        assert panel.x()>=0&&panel.y()>=0&&panel.x()+panel.w()<=width+.01&&panel.y()+panel.h()<=height+.01;
        var logical=new OverlayGeometry.Rect(14,50,60,17);
        var b=OverlayGeometry.map(logical,panel.x(),panel.y(),s);
        assert b.contains(b.x()+b.w()/2,b.y()+b.h()/2);
        assert !b.contains(b.x()-1,b.y());
    }
    var a=OverlayGeometry.place(950,600,202,300,.2,.15);var b=OverlayGeometry.place(950,600,202,180,.2,.15);
    assert a.x()==b.x()&&a.y()==b.y(); // no jump when rows are removed
    var inventory=new OverlayGeometry.Rect(380,180,176,166);
    var chosen=OverlayGeometry.avoid(new OverlayGeometry.Rect(375,160,202,300),inventory,950,600);
    assert chosen!=null&&!chosen.intersects(inventory);
    var cfg=Config.fromSources("{\"shoppingX\": 5,\"shoppingY\": -2,\"shoppingScale\":999,\"notificationCorner\":\"bad\"}",null);
    assert cfg.shoppingX()==1&&cfg.shoppingY()==0&&cfg.shoppingScale()==140&&cfg.notificationCorner().equals("TOP_RIGHT");
    cfg.resetShopping();assert cfg.shoppingX()==0&&cfg.shoppingScale()==100;
    var center=new NotificationCenter();
    center.post(NotificationCenter.Kind.SUCCESS,"Completed","Item",null,"",0,3000,true);
    assert center.active(300).size()==1&&center.active(3300).isEmpty()&&center.history().size()==1;
    for(int i=0;i<130;i++)center.post(NotificationCenter.Kind.INFO,"Info","Safe",null,"",i,3000,true);
    assert center.history().size()==100&&center.active(130).size()==4;
    System.out.println("Native mouse button, scaled hitboxes, stable anchors, menu avoidance, config and notification lifecycle passed");
 }
}
