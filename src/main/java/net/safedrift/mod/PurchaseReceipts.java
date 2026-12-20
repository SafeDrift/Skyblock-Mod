package net.safedrift.mod;

import java.util.regex.*;
import java.util.*;

/** Strictly parse server-origin successful transactions, never player chat, orders or clicks. */
final class PurchaseReceipts {
    private static final String N="([0-9][0-9,]{0,8})";
    private static final String COINS="[0-9][0-9,]{0,17}(?:\\.[0-9]{1,2})? coins!";
    private static final Pattern BAZAAR=Pattern.compile("^\\[Bazaar] Bought "+N+"x (.{1,100}) for "+COINS+"$");
    private static final Pattern AUCTION=Pattern.compile("^You purchased (.{1,110}) for "+COINS+"$");
    private static final Pattern STACK=Pattern.compile("^"+N+"x (.{1,100})$");
    record Receipt(String market,String name,int quantity){}
    static String name(String s){
        if(s==null)return "";
        return s.replaceFirst("^\\[Lvl [0-9]{1,3}]\\s+","").strip().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);
    }
    private static int qty(String s){try{int n=Integer.parseInt(s.replace(",",""));return n>0&&n<=100000?n:0;}catch(Exception e){return 0;}}
    static Receipt parse(String raw){
        if(raw==null||raw.length()>250)return null;
        String text=raw.strip();Matcher m=BAZAAR.matcher(text);
        if(m.matches()){int q=qty(m.group(1));return q>0?new Receipt("bazaar",name(m.group(2)),q):null;}
        m=AUCTION.matcher(text);
        if(m.matches()){String item=m.group(1);int q=1;Matcher stack=STACK.matcher(item);
            if(stack.matches()){q=qty(stack.group(1));item=stack.group(2);}
            if(q>0)return new Receipt("auction",name(item),q);
        }
        return null;
    }
    static boolean matches(Receipt r,ShoppingList.Product p){
        return !p.done()&&r.market.equals(p.purchase().market())&&r.name.equals(name(p.purchase().name()));
    }
    static String identity(String id,String rarity){return id+"|"+rarity.toUpperCase(Locale.ROOT).replace(' ','_');}
    static String wanted(ShoppingList.Product p){return identity(p.purchase().id(),p.purchase().rarity());}
    // Auction completion must have both a successful receipt and an exact positive inventory delta.
    static ShoppingList.Product uniqueWithEvidence(Receipt r,List<ShoppingList.Product> candidates,Map<String,Integer> evidence,String preferred){
        var matches=candidates.stream().filter(p->matches(r,p)&&evidence.getOrDefault(wanted(p),0)>0).toList();
        if(matches.size()==1)return matches.getFirst();
        if(preferred!=null)return matches.stream().filter(p->p.key().equals(preferred)).findFirst().orElse(null);
        return null;
    }
}
