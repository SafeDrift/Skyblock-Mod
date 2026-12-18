package net.safedrift.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ResolvableProfile;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.google.common.collect.ImmutableMultimap;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Local observation plus verified catalog appearances, rendered with Minecraft's own item renderer. */
final class ObservedItems {
    private final Map<String,ItemStack> byId=new LinkedHashMap<>();
    private record AttributeKey(String code,String name){}
    private final Map<AttributeKey,ItemStack> menuAttributes=new LinkedHashMap<>();
    private static final java.util.regex.Pattern ATTRIBUTE_SOURCE=java.util.regex.Pattern.compile("^Source:\\s+(.{1,100} Shard)\\s+\\(([CUREL][0-9]{1,4})\\)$");
    private record IconKey(TrackerData.Icon icon, String section,boolean modelInstalled){}
    private final Map<IconKey,ItemStack> catalog=new LinkedHashMap<>();
    private Map<String,Identifier> packModels=null;
    int count(){return byId.size();}
    void clear(){byId.clear();menuAttributes.clear();catalog.clear();packModels=null;}
    void observe(Minecraft mc){
        if(mc.player==null)return;
        var inv=mc.player.getInventory();
        for(int i=0;i<inv.getContainerSize();i++)remember(inv.getItem(i));
        // Passively learn item models from menus the player opens themselves; no menu clicks or commands.
        if(mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen)
            for(var slot:screen.getMenu().slots)remember(slot.getItem());
    }
    // Native menu stacks can omit the usual Bazaar product ID. Use the explicit Source
    // name and short ID instead; only inspect the player's currently open Attribute Menu.
    static boolean attributeMenu(String title){return title.matches("(?:\\([0-9]+/[0-9]+\\) )?Attribute Menu");}
    static String[] attributeSource(String lore){
        var match=ATTRIBUTE_SOURCE.matcher(lore.strip());
        return match.matches()?new String[]{match.group(2),match.group(1)}:null;
    }
    void observeAttributeMenu(Minecraft mc){
        if(!(mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen)
            || !attributeMenu(screen.getTitle().getString()))return;
        for(var slot:screen.getMenu().slots){
            var stack=slot.getItem();if(stack.isEmpty())continue;
            var lore=stack.get(DataComponents.LORE);if(lore==null)continue;
            for(var line:lore.lines()){
                String[] source=attributeSource(line.getString());if(source==null)continue;
                var key=new AttributeKey(source[0],source[1]);
                if(!menuAttributes.containsKey(key)&&menuAttributes.size()<500){
                    var art=stack.copy();art.setCount(1);
                    menuAttributes.put(key,art);
                }
                break;
            }
        }
    }
    private void remember(ItemStack stack){
        if(stack.isEmpty())return;
        var custom=stack.get(DataComponents.CUSTOM_DATA);
        if(custom==null)return;
        var tag=custom.copyTag();
        var attr=tag.getCompound("ExtraAttributes").orElse(tag);
        String id=attr.getStringOr("id","");
        if(!id.matches("[A-Z0-9_:-]{1,100}"))return;
        if(!byId.containsKey(id)&&byId.size()>=1024)byId.remove(byId.keySet().iterator().next());
        byId.put(id,stack.copy());
    }
    // Build the payload locally from an allowlisted content hash, not arbitrary service URLs/profiles.
    static String skinProperty(String hash){
        if(hash==null||!hash.matches("[a-f0-9]{32,64}"))return null;
        return Base64.getEncoder().encodeToString(("{\"textures\":{\"SKIN\":{\"url\":\"https://textures.minecraft.net/texture/"+hash+"\"}}}").getBytes(StandardCharsets.UTF_8));
    }
    private static final Map<String,String> LEGACY=Map.ofEntries(
        Map.entry("SKULL_ITEM","player_head"),Map.entry("IRON_BARDING","iron_horse_armor"),Map.entry("GOLD_BARDING","golden_horse_armor"),
        Map.entry("DIAMOND_BARDING","diamond_horse_armor"),Map.entry("GOLD_INGOT","gold_ingot"),Map.entry("INK_SACK","ink_sac"),
        Map.entry("REDSTONE_COMPARATOR","comparator"),Map.entry("EXP_BOTTLE","experience_bottle"),Map.entry("WATCH","clock"),Map.entry("STAINED_GLASS_PANE","white_stained_glass_pane"));
    ItemStack icon(TrackerData.Row row,String section){
        if(section.equals("attributes")&&!row.attributeCode().isBlank()){
            ItemStack nativeArt=menuAttributes.get(new AttributeKey(row.attributeCode(),row.name()));
            if(nativeArt!=null)return nativeArt;
        }
        TrackerData.Icon icon=row.icon();
        if(icon==null)return icon(row.id(),section);
        // Prefer catalog art for the target variant. Observed inventory art is only a fallback
        // for the exact item ID, never used to represent an unrelated pet or shard.
        if(icon.equals(TrackerData.Icon.EMPTY)){
            ItemStack exact=byId.get(row.id());if(exact!=null)return exact;
            if(!section.equals("attributes"))return icon(row.id(),section);
            Identifier matched=packModel(row.id());
            if(matched==null)return icon(row.id(),section);
            icon=new TrackerData.Icon("AMETHYST_SHARD",matched.toString(),"");
        }
        var mc=Minecraft.getInstance();
        Identifier model=Identifier.tryParse(icon.model());
        boolean installed=model!=null&&!icon.model().isEmpty()&&mc.getResourceManager().getResource(
            Identifier.fromNamespaceAndPath(model.getNamespace(),"items/"+model.getPath()+".json")).isPresent();
        var key=new IconKey(icon,section,installed);
        var previous=catalog.get(key);if(previous!=null)return previous;
        ItemStack stack=null;
        String mat=LEGACY.getOrDefault(icon.material(),icon.material().toLowerCase(Locale.ROOT));
        if(!mat.isBlank()){
            Identifier id=Identifier.tryParse("minecraft:"+mat);
            if(id!=null&&BuiltInRegistries.ITEM.containsKey(id)){
                Item base=BuiltInRegistries.ITEM.getValue(id);
                if(base!=Items.AIR)stack=new ItemStack(base);
            }
        }
        String skin=skinProperty(icon.texture());
        if(skin!=null){
            if(stack==null||!stack.is(Items.PLAYER_HEAD))stack=new ItemStack(Items.PLAYER_HEAD);
            UUID id=UUID.nameUUIDFromBytes(("safedrift:"+icon.texture()).getBytes(StandardCharsets.UTF_8));
            var props=new PropertyMap(ImmutableMultimap.of("textures",new Property("textures",skin)));
            stack.set(DataComponents.PROFILE,ResolvableProfile.createResolved(new GameProfile(id,"SafeDriftIcon",props)));
        }
        if(installed){
            // Server resource-pack item models only when actually present; no missing-model cube.
            if(stack==null)stack=new ItemStack(Items.PAPER);
            stack.set(DataComponents.ITEM_MODEL,model);
        }else if(stack==null|| (stack.is(Items.PLAYER_HEAD)&&skin==null)){
            return icon(row.id(),section);
        }else if(!icon.model().isBlank()&&icon.model().startsWith("hypixel_skyblock:")&&skin==null&&byId.containsKey(row.id())){
            return byId.get(row.id());
        }
        if(catalog.size()>=1024)catalog.remove(catalog.keySet().iterator().next());
        catalog.put(key,stack);return stack;
    }
    private Identifier packModel(String itemId){
        if(itemId==null||!itemId.matches("SHARD_[A-Z0-9_]+"))return null;
        if(packModels==null){
            Map<String,Identifier> models=new HashMap<>();Set<String> ambiguous=new HashSet<>();
            var resources=Minecraft.getInstance().getResourceManager().listResources("items",id->id.getNamespace().equals("hypixel_skyblock")&&id.getPath().endsWith(".json"));
            for(var id:resources.keySet()){
                String path=id.getPath().substring("items/".length(),id.getPath().length()-5);
                String name=path.substring(path.lastIndexOf('/')+1).toUpperCase(Locale.ROOT);
                if(!name.startsWith("SHARD_"))continue;
                var model=Identifier.fromNamespaceAndPath(id.getNamespace(),path);
                if(models.putIfAbsent(name,model)!=null)ambiguous.add(name);
            }
            ambiguous.forEach(models::remove);packModels=models;
        }
        return packModels.get(itemId);
    }
    ItemStack icon(String id,String section){
        ItemStack exact=byId.get(id);if(exact!=null)return exact;
        if(!id.isBlank())return switch(section){case "attributes"->new ItemStack(Items.AMETHYST_SHARD);default->new ItemStack(Items.PAPER);};
        return switch(section){case "accessories"->new ItemStack(Items.NETHER_STAR);case "attributes"->new ItemStack(Items.AMETHYST_SHARD);case "pets"->new ItemStack(Items.PLAYER_HEAD);case "settings"->new ItemStack(Items.COMPARATOR);case "development"->new ItemStack(Items.COMMAND_BLOCK);default->new ItemStack(Items.BOOK);};
    }
}
