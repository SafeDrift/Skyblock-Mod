package net.safedrift.mod;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Dedicated local, non-pausing cursor mode; no fake key presses or game actions. */
final class ShoppingCursorScreen extends Screen {
    ShoppingCursorScreen(){super(Component.literal("SafeDrift Shopping Cursor"));}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void extractBackground(GuiGraphicsExtractor g,int x,int y,float delta){}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float delta){
        // The same native overlay renders via Fabric afterExtract, at its unchanged position.
        super.extractRenderState(g,x,y,delta);
        g.centeredText(font,"SafeDrift shopping · Esc to resume",width/2,height-18,0xffddebf3);
    }
}
