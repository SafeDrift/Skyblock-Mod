package net.safedrift.mod;

import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import java.util.*;
import java.util.regex.Pattern;

/** No network writes. Observe only local player inventory and incoming system receipts. */
final class PurchaseObservation {
    private static final Pattern RARITY=Pattern.compile("^(VERY SPECIAL|DIVINE|MYTHIC|LEGENDARY|EPIC|RARE|UNCOMMON|COMMON|SPECIAL)(?:\\s|$)");
    private record Pending(PurchaseReceipts.Receipt receipt,long until,String preferred){}
    private record Gain(String identity,int amount,long when){}
    private final ArrayDeque<Pending> pending=new ArrayDeque<>();
    private final ArrayList<Gain> gains=new ArrayList<>();
    private Map<String,Integer> previous=null;
    private String lastReceipt="";
    private long lastAt=0;
    void clear(){pending.clear();gains.clear();previous=null;lastReceipt="";lastAt=0;}
    static String[] identity(ItemStack stack){
        try{
            if(stack.isEmpty())return null;
            var custom=stack.get(DataComponents.CUSTOM_DATA);if(custom==null)return null;
            var tag=custom.copyTag();var attr=tag.getCompound("ExtraAttributes").orElse(tag);
            String id=attr.getStringOr("id",""),rarity="";
            if("PET".equals(id)){
                var p=JsonParser.parseString(attr.getStringOr("petInfo","")).getAsJsonObject();
                String type=TrackerData.str(p,"type",""),tier=TrackerData.str(p,"tier","");
                if(!type.matches("[A-Z0-9_]{1,90}")||!tier.matches("[A-Z_]{1,20}"))return null;
                id="PET:"+type;rarity=tier;
            }else{
                var lore=stack.get(DataComponents.LORE);
                if(lore!=null)for(var line:lore.lines()){
                    var match=RARITY.matcher(line.getString().replace("§","").strip());
                    if(match.find())rarity=match.group(1).replace(' ','_');
                }
            }
            return id.matches("[A-Z0-9_:-]{1,100}")?new String[]{id,rarity}:null;
        }catch(RuntimeException err){return null;}
    }
    private static Map<String,Integer> scan(Minecraft mc){
        Map<String,Integer> totals=new HashMap<>();
        if(mc.player==null)return totals;
        var inv=mc.player.getInventory();
        for(int i=0;i<inv.getContainerSize();i++){
            var stack=inv.getItem(i);var id=identity(stack);
            if(id==null)continue;
            totals.merge(PurchaseReceipts.identity(id[0],""),stack.getCount(),Integer::sum);
            if(!id[1].isBlank())totals.merge(PurchaseReceipts.identity(id[0],id[1]),stack.getCount(),Integer::sum);
        }
        return totals;
    }
    void receive(Minecraft mc,String raw){
        if(!SafeDriftClient.config.autoPurchaseDetection||!PurchaseOverlay.eligible())return;
        var receipt=PurchaseReceipts.parse(raw);
        if(receipt==null)return;
        long now=System.currentTimeMillis();
        if(raw.equals(lastReceipt)&&now-lastAt<250)return;
        lastReceipt=raw;lastAt=now;
        var products=PurchaseOverlay.list().products();
        var candidates=products.stream().filter(p->PurchaseReceipts.matches(receipt,p)).toList();
        if(candidates.isEmpty())return;
        if(receipt.market().equals("bazaar")){
            // Exact successful server receipt, not an order placed or menu click.
            if(candidates.size()==1)PurchaseOverlay.observed(candidates.getFirst().key(),receipt.quantity());
        }else{
            if(pending.size()>=40)pending.removeFirst();
            pending.addLast(new Pending(receipt,now+60000,PurchaseOverlay.lastProduct()));
            tick(mc);
        }
    }
    void tick(Minecraft mc){
        if(!SafeDriftClient.config.autoPurchaseDetection||!PurchaseOverlay.eligible()||PurchaseOverlay.list().remaining()==0){clear();return;}
        long now=System.currentTimeMillis();
        boolean auction=PurchaseOverlay.list().products().stream().anyMatch(p->!p.done()&&p.purchase().market().equals("auction"));
        if(!auction){clear();return;}
        var counts=scan(mc);
        if(previous!=null)for(var e:counts.entrySet()){
            int delta=e.getValue()-previous.getOrDefault(e.getKey(),0);
            if(delta>0)gains.add(new Gain(e.getKey(),delta,now));
        }
        previous=counts;
        // Only very recent positive changes; require actual confirmed chat receipt before consuming.
        gains.removeIf(g->now-g.when()>2500);
        if(gains.size()>400)gains.subList(0,gains.size()-400).clear();
        pending.removeIf(p->now>p.until());
        var it=pending.iterator();
        while(it.hasNext()){
            var p=it.next();
            Map<String,Integer> evidence=new HashMap<>();
            for(var g:gains)evidence.merge(g.identity(),g.amount(),Integer::sum);
            var product=PurchaseReceipts.uniqueWithEvidence(p.receipt(),PurchaseOverlay.list().products(),evidence,p.preferred());
            if(product==null)continue;
            String wanted=PurchaseReceipts.wanted(product);
            int n=Math.min(p.receipt().quantity(),Math.min(product.left(),evidence.getOrDefault(wanted,0)));
            // Do not infer partial fulfillment of a single auction receipt without the entire amount.
            if(n<Math.min(p.receipt().quantity(),product.left()))continue;
            int consumed=n;
            // ID-only and rarity-specific counters represent the same acquisition: consume both.
            String base=PurchaseReceipts.identity(product.purchase().id(),"");
            for(String identity:new LinkedHashSet<>(List.of(wanted,base))){
                int left=consumed;
                for(int i=0;i<gains.size()&&left>0;i++){var g=gains.get(i);if(!g.identity().equals(identity))continue;int k=Math.min(left,g.amount());gains.set(i,new Gain(identity,g.amount()-k,g.when()));left-=k;}
            }
            // A rarity-less receipt consumed an ID-only gain; discard ambiguous same-ID tier evidence.
            if(wanted.equals(base))gains.removeIf(g->g.identity().startsWith(product.purchase().id()+"|"));
            gains.removeIf(g->g.amount()==0);it.remove();
            PurchaseOverlay.observed(product.key(),n);
        }
    }
}
