package net.safedrift.mod;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.util.function.Supplier;
import com.mojang.blaze3d.platform.InputConstants;
import static net.safedrift.mod.Theme.*;

/** Workspace controls use Minecraft's x, y, width, height constructor order. */
final class WorkspaceButton extends AbstractWidget {
    private final Font font;
    private final boolean selected;
    private final Runnable run;
    private final String subtitle;
    private final Supplier<ItemStack> icon;
    WorkspaceButton(Font font,int x,int y,int w,int h,String label,boolean selected,Runnable run){
        this(font,x,y,w,h,label,selected,run,null,null);
    }
    WorkspaceButton(Font font,int x,int y,int w,int h,String label,boolean selected,Runnable run,String subtitle,Supplier<ItemStack> icon){
        super(x,y,w,h,Component.literal(label));
        this.font=font;this.selected=selected;this.run=run;this.subtitle=subtitle;this.icon=icon;
    }
    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g,int mx,int my,float d){
        boolean hover=isHoveredOrFocused();
        g.fill(getX(),getY(),getX()+width,getY()+height,selected?SELECTED:hover?0xff30343b:SURFACE);
        if(selected)g.fill(getX(),getY(),getX()+2,getY()+height,ACCENT);
        g.outline(getX(),getY(),width,height,hover?ACCENT:BORDER);
        if(subtitle!=null){
            int contentX=getX()+7;
            if(icon!=null){
                g.fill(contentX,getY()+10,contentX+22,getY()+32,SIDE);
                g.item(icon.get(),contentX+3,getY()+13);
                contentX+=28;
            }
            int max=Math.max(0,getX()+width-contentX-5);
            String label=font.plainSubstrByWidth(getMessage().getString(),max);
            g.text(font,label,contentX,getY()+11,hover?ACCENT:TEXT,false);
            g.text(font,font.plainSubstrByWidth(subtitle,max),contentX,getY()+24,MUTED,false);
        }else{
            String label=font.plainSubstrByWidth(getMessage().getString(),Math.max(0,width-8));
            g.text(font,label,getX()+(width-font.width(label))/2,getY()+(height-8)/2,selected?ACCENT:TEXT,false);
        }
    }
    @Override public void onClick(MouseButtonEvent e,boolean dbl){run.run();}
    @Override public boolean keyPressed(KeyEvent e){
        if(isFocused()&&(e.key()==InputConstants.KEY_RETURN||e.key()==InputConstants.KEY_SPACE)){run.run();return true;}
        return false;
    }
    @Override protected void updateWidgetNarration(NarrationElementOutput out){defaultButtonNarrationText(out);}
}
