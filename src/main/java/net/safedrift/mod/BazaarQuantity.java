package net.safedrift.mod;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.world.inventory.Slot;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.regex.Pattern;

/** Local text prefill only; requires a real click on a matching Bazaar custom-amount slot.
 * No packet, fake mouse/key event, sign submission or purchase confirmation. Fail closed. */
final class BazaarQuantity {
    private static final Method SLOT=method(AbstractContainerScreen.class,"getHoveredSlot",double.class,double.class);
    private static final Field MESSAGES=field("messages"),LINE=field("line"),INPUT=field("signField");
    private record Intent(String product,int quantity,long expires){}
    private static Intent intent;
    private static Field field(String name){try{var f=AbstractSignEditScreen.class.getDeclaredField(name);return f.trySetAccessible()?f:null;}catch(Exception e){return null;}}
    private static Method method(Class<?> type,String name,Class<?>... args){try{var m=type.getDeclaredMethod(name,args);return m.trySetAccessible()?m:null;}catch(Exception e){return null;}}
    static void clear(){intent=null;}
    static boolean matchesTitle(String title,String product){
        String t=title.toLowerCase(Locale.ROOT).strip(),p=product.toLowerCase(Locale.ROOT).strip();
        return !p.isBlank()&&(t.contains("instant buy")||t.contains("buy instantly")||t.contains("bazaar"))
                &&Pattern.compile("(?<![a-z0-9])"+Pattern.quote(p)+"(?![a-z0-9])").matcher(t).find();
    }
    static boolean validSign(String[] lines,int line){
        return line==0&&lines!=null&&lines.length==4&&lines[0].isBlank()
            &&lines[1].strip().matches("\\^{3,32}")
            &&(lines[2].strip()+" "+lines[3].strip()).equalsIgnoreCase("Enter amount to order");
    }
    static void install(){
        ScreenEvents.AFTER_INIT.register((mc,screen,w,h)->{
            if(screen instanceof AbstractSignEditScreen sign){Intent i=intent;clear();if(i==null||System.currentTimeMillis()>i.expires||!SafeDriftClient.config.prefillQuantity||!PurchaseOverlay.eligible())return;
                try {
                    var p=PurchaseOverlay.list().product(i.product);
                    if(p==null||p.done()||p.left()!=i.quantity||i.quantity<1||i.quantity>100000||MESSAGES==null||LINE==null||INPUT==null)return;
                    if(!validSign((String[])MESSAGES.get(sign),LINE.getInt(sign)))return;
                    ((TextFieldHelper)INPUT.get(sign)).insertText(Integer.toString(i.quantity));
                }catch(Exception ignored){}
                return;
            }
            // Any different GUI before the sign invalidates the intent.
            clear();
            if(!(screen instanceof AbstractContainerScreen<?> container))return;
            ScreenMouseEvents.beforeMouseClick(screen).register((sc,event)->{
                clear();
                if(event.button()!=InputConstants.MOUSE_BUTTON_LEFT||!SafeDriftClient.config.prefillQuantity||!PurchaseOverlay.eligible()||SLOT==null||!container.getMenu().getCarried().isEmpty())return;
                try{
                    String key=PurchaseOverlay.lastProduct();var p=key==null?null:PurchaseOverlay.list().product(key);
                    if(p==null||p.done()||!p.purchase().market().equals("bazaar")||!matchesTitle(sc.getTitle().getString(),p.purchase().name()))return;
                    Slot slot=(Slot)SLOT.invoke(container,event.x(),event.y());
                    if(slot==null||!slot.hasItem()||slot.container==mc.player.getInventory())return;
                    String name=slot.getItem().getHoverName().getString().toLowerCase(Locale.ROOT).strip();
                    if(!(name.contains("custom amount")||name.contains("custom quantity")))return;
                    if(p.left()>0&&p.left()<=100000)intent=new Intent(key,p.left(),System.currentTimeMillis()+5000);
                }catch(Exception ignored){}
            });
        });
    }
}
