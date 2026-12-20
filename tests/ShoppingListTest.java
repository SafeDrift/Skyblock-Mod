package net.safedrift.mod;
import java.util.*;
import com.google.gson.JsonParser;
public final class ShoppingListTest{
 static TrackerData.Row row(String id,TrackerData.Purchase p){
    return new TrackerData.Row(id,id,p.rarity(),"Purchase","",p.cost(),null,null,false,List.of(),p.auctionId(),"",TrackerData.Icon.EMPTY,"",List.of(p));
 }
 public static void main(String[] args){
    var p=new TrackerData.Purchase("PET:MITHRIL_GOLEM","Mithril Golem","auction",1,"MYTHIC",24800000.0,"b".repeat(32),TrackerData.Icon.EMPTY,"");
    var b=new TrackerData.Purchase("RECOMBOBULATOR_3000","Recombobulator 3000","bazaar",1,"",100.0,"",TrackerData.Icon.EMPTY,"");
    var list=new ShoppingList();long now=System.currentTimeMillis()/1000,ms=now*1000;
    var snap=new TrackerData.Snapshot("SafeDrift","Orange","normal",now,Map.of(),"0.1.9");
    list.bind(snap);
    var r=row("PET:MITHRIL_GOLEM",p);
    list.focus(list.single("pets",r,now));list.addFocus();
    assert list.add("pets",r,now)==0;assert list.entries().size()==1;
    assert ShoppingList.command(list.entries().getFirst(),now,true).startsWith("viewauction ");
    assert ShoppingList.command(list.entries().getFirst(),now+1000,true).equals("ahs Mithril Golem");
    assert MarketAction.purchaseCommand(b,true).equals("bz Recombobulator 3000");
    for(int i=0;i<4;i++)assert list.add("accessories",row("A"+i,b),now)==1;
    list.showQueue();assert list.products().size()==2;
    var recomb=list.products().getLast();assert recomb.left()==4&&recomb.total()==400.0;
    var partial=list.completeProduct(recomb.key(),2,ms);assert !partial.finished()&&partial.product().left()==2&&partial.product().total()==200.0;
    list.prune(ms+421);assert list.product(recomb.key()).left()==2;
    assert list.add("accessories",row("A0",b),now)==0; // completed line is still deduplicated during this plan.
    var receipt=PurchaseReceipts.parse("[Bazaar] Bought 2x Recombobulator 3000 for 20,000,000 coins!");
    assert receipt.quantity()==2&&PurchaseReceipts.matches(receipt,list.product(recomb.key()));
    assert PurchaseReceipts.parse("Player: [Bazaar] Bought 2x Recombobulator 3000 for 20,000,000 coins!")==null;
    assert PurchaseReceipts.parse("[Bazaar] Buy Order Setup! 2x Recombobulator 3000")==null;
    var complete=list.completeProduct(recomb.key(),2,ms+700);assert complete.finished()&&!complete.allFinished();
    list.prune(ms+1121);assert list.products().size()==1&&list.completed()==1;
    var pet=list.products().getFirst();
    var ah=PurchaseReceipts.parse("You purchased [Lvl 100] Mithril Golem for 24,800,000 coins!");
    assert ah!=null&&PurchaseReceipts.matches(ah,pet);
    assert PurchaseReceipts.uniqueWithEvidence(ah,list.products(),Map.of("PET:MITHRIL_GOLEM|LEGENDARY",1),null)==null;
    assert PurchaseReceipts.uniqueWithEvidence(ah,list.products(),Map.of("PET:MITHRIL_GOLEM|MYTHIC",1),null).key().equals(pet.key());
    assert list.completeManual(pet.key(),ms+1200).allFinished();
    assert list.shown();list.prune(ms+1621);assert !list.shown()&&list.entries().isEmpty();
    assert list.add("pets",r,now)==1;
    list.bind(new TrackerData.Snapshot("SafeDrift","Pear","normal",now,Map.of(),"0.1.9"));assert list.entries().isEmpty();
    list.bind(snap);assert list.remaining()==1;list.showQueue();list.removeProduct(list.products().getFirst().key());assert list.entries().isEmpty()&&!list.shown();
    var bad=JsonParser.parseString("{\"shopping\":[{\"id\":\"X\",\"name\":\"x; /pay\",\"market\":\"bazaar\",\"quantity\":1}]}").getAsJsonObject();
    assert TrackerData.shopping(bad).isEmpty();
    System.out.println("Shopping aggregation, partial quantities, receipt allowlist, exact rarity evidence, deduplication, completion, empty hide and profile isolation passed");
 }
}
