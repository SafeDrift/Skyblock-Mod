package net.safedrift.mod;
import java.lang.reflect.Field;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** Use native chest/inventory rectangle (including recipe-book offsets) when available. */
final class ContainerGeometry {
    private static final Field LEFT=field("leftPos"), TOP=field("topPos"), W=field("imageWidth"), H=field("imageHeight");
    private static Field field(String n){try{var f=AbstractContainerScreen.class.getDeclaredField(n);return f.trySetAccessible()?f:null;}catch(ReflectiveOperationException|RuntimeException e){return null;}}
    static OverlayGeometry.Rect bounds(Screen screen){
        if(!(screen instanceof AbstractContainerScreen<?>))return null;
        try{
            if(LEFT!=null&&TOP!=null&&W!=null&&H!=null){
                int x=LEFT.getInt(screen),y=TOP.getInt(screen),w=W.getInt(screen),h=H.getInt(screen);
                if(w>0&&h>0)return new OverlayGeometry.Rect(x-3,y-3,w+6,h+6);
            }
        }catch(IllegalAccessException|RuntimeException ignored){}
        return new OverlayGeometry.Rect(screen.width/2f-92,screen.height/2f-110,184,220);
    }
}
