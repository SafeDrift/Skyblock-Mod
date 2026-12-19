package net.safedrift.mod;
import java.util.*;
import com.google.gson.JsonParser;
public final class ShoppingListTest{
 public static void main(String[] args){
    var p=new TrackerData.Purchase("PET:MITHRIL_GOLEM","Mithril Golem","auction",1,"MYTHIC",24800000.0,"b".repeat(32),TrackerData.Icon.EMPTY,"");
    var b=new TrackerData.Purchase("SHARD_PACKMASTER","Packmaster Shard","bazaar",23,"LEGENDARY",2300.0,"",TrackerData.Icon.EMPTY,"L51");
    var row=new TrackerData.Row("PET:MITHRIL_GOLEM","Mithril Golem","MYTHIC","Purchase","LEGENDARY → MYTHIC",24800000.0,null,null,false,List.of(),"b".repeat(32),"",TrackerData.Icon.EMPTY,"",List.of(p));
    var list=new ShoppingList();long now=System.currentTimeMillis()/1000;
    var snap=new TrackerData.Snapshot("SafeDrift","Orange","normal",now,Map.of(),"0.1.9");
    list.bind(snap);
    list.focus(list.single("pets",row,now));list.addFocus();
    assert list.add("pets",row,now)==0;assert list.entries().size()==1;
    list.remove(list.entries().getFirst().key());
    assert list.add("pets",row,now)==1;
    assert list.add("pets",row,now)==0;
    var e=list.entries().getFirst();
    assert ShoppingList.command(e,now,true).startsWith("viewauction ");
    assert ShoppingList.command(e,now+1000,true).equals("ahs Mithril Golem");
    assert MarketAction.purchaseCommand(b,true).equals("bz Packmaster Shard");
    list.toggle(e.key());assert list.remaining()==0;assert ShoppingList.command(list.get(e.key()),now,true)==null;
    list.toggle(e.key());assert list.remaining()==1;
    list.bind(new TrackerData.Snapshot("SafeDrift","Pear","normal",now,Map.of(),"0.1.9"));assert list.entries().isEmpty();
    list.bind(snap);assert list.remaining()==1;
    list.remove(e.key());assert list.entries().isEmpty();
    var bad=JsonParser.parseString("{\"shopping\":[{\"id\":\"X\",\"name\":\"x; /pay\",\"market\":\"bazaar\",\"quantity\":1}]}").getAsJsonObject();
    assert TrackerData.shopping(bad).isEmpty();
    System.out.println("Shopping quantity, route allowlist, freshness, deduplication and profile isolation passed");
 }
}
