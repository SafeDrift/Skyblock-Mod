package net.safedrift.mod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import java.util.*;

/** Client-observed items are not a full profile or inventory-bag ownership proof. */
final class ObservedItems {
    private final Map<String,ItemStack> byId=new LinkedHashMap<>();
    int count(){return byId.size();}
    void clear(){byId.clear();}
    void observe(Minecraft mc){
        if(mc.player==null)return;
        var inv=mc.player.getInventory();
        for(int i=0;i<inv.getContainerSize();i++){
            var stack=inv.getItem(i);
            if(stack.isEmpty())continue;
            var custom=stack.get(DataComponents.CUSTOM_DATA);
            if(custom==null)continue;
            var tag=custom.copyTag();
            var attr=tag.getCompound("ExtraAttributes").orElse(tag);
            String id=attr.getStringOr("id","");
            if(!id.matches("[A-Z0-9_:-]{1,100}"))continue;
            if(byId.size()<512||byId.containsKey(id))byId.put(id,stack.copy());
        }
    }
    ItemStack icon(String id,String section){
        ItemStack exact=byId.get(id);if(exact!=null)return exact;
        return switch(section){case "accessories"->new ItemStack(Items.NETHER_STAR);case "attributes"->new ItemStack(Items.AMETHYST_SHARD);case "pets"->new ItemStack(Items.PLAYER_HEAD);case "settings"->new ItemStack(Items.COMPARATOR);case "development"->new ItemStack(Items.COMMAND_BLOCK);default->new ItemStack(Items.BOOK);};
    }
}
