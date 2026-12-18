package net.safedrift.mod;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Do not display or narrate a pasted owner credential. */
final class SecretEditBox extends EditBox {
    SecretEditBox(Font font,int x,int y,int w,int h,String label){
        super(font,x,y,w,h,Component.literal(label));
        setMaxLength(128);
        addFormatter((s,offset)->FormattedCharSequence.forward("•".repeat(s.length()),Style.EMPTY));
    }
    @Override protected MutableComponent createNarrationMessage(){return Component.literal("Private credential field");}
    @Override public String getHighlighted(){return "";}
}
