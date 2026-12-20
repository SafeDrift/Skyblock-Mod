package net.safedrift.mod;
import java.util.*;
import java.util.regex.Pattern;

final class TrackerSort {
    static final List<String> RARITIES=List.of("COMMON","UNCOMMON","RARE","EPIC","LEGENDARY","MYTHIC","DIVINE","SPECIAL","VERY_SPECIAL");
    static final Set<String> ORDERS=Set.of("plan","cheap","expensive","name","mp","gain","closest","quantity","savings","rarity");
    static final Set<String> OPTIONS=Set.of("missing","owned","priced","unpriced","recomb","enrich","direct","fuse","COMMON","UNCOMMON","RARE","EPIC","LEGENDARY","MYTHIC","DIVINE","SPECIAL","VERY_SPECIAL");
    static Set<String> clean(Set<String> filters){if(filters==null)return Set.of("missing");var copy=new HashSet<>(filters);copy.retainAll(OPTIONS);return Set.copyOf(copy);}
    static String order(String s){return s!=null&&ORDERS.contains(s)?s:"plan";}
    static int rarity(String s){return RARITIES.indexOf(s.replace(' ','_').toUpperCase(Locale.ROOT));}
    static int level(TrackerData.Row r){var m=Pattern.compile("(\\d+)/(\\d+)").matcher(r.progress());return m.find()?Integer.parseInt(m.group(1)):-1;}
    static int quantity(TrackerData.Row r){var m=Pattern.compile("(\\d+) needed").matcher(r.progress());return m.find()?Integer.parseInt(m.group(1)):Integer.MAX_VALUE;}
    static int gain(TrackerData.Row r){var m=Pattern.compile("\\+(\\d+) MP").matcher(r.progress());return m.find()?Integer.parseInt(m.group(1)):-1;}
    static boolean recomb(TrackerData.Row r){return r.action().toLowerCase(Locale.ROOT).contains("recomb")&&!r.complete()||r.details().contains("Needs recombobulation");}
    static boolean enrich(TrackerData.Row r){return r.details().contains("Needs enrichment");}
    static double savings(TrackerData.Row r,Map<String,TrackerData.Row> direct){var d=direct.get(r.id());return d==null||d.cost()==null||r.cost()==null?0:Math.max(0,d.cost()-r.cost());}
    static boolean matches(TrackerData.Row r,Set<String> f, String query){
        if(!(r.name()+" "+r.action()+" "+r.rarity()+" "+String.join(" ",r.details())).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))return false;
        if(f.contains("missing")!=f.contains("owned")&&(r.complete()==f.contains("missing")))return false;
        if(f.contains("priced")!=f.contains("unpriced")&&((r.cost()==null)==f.contains("priced")))return false;
        if(f.contains("recomb")||f.contains("enrich"))if(!(f.contains("recomb")&&recomb(r)||f.contains("enrich")&&enrich(r)))return false;
        if(f.contains("direct")!=f.contains("fuse")&&!r.complete()&&!(f.contains("direct")&&r.action().equals("Purchase")||f.contains("fuse")&&r.action().equals("Fuse")))return false;
        if(RARITIES.stream().anyMatch(f::contains)&&!f.contains(r.rarity().replace(' ','_')))return false;
        return true;
    }
    static Comparator<TrackerData.Row> comparator(String sort,Map<String,TrackerData.Row> direct){
        var asc=Comparator.<TrackerData.Row,Double>comparing(TrackerData.Row::cost,Comparator.nullsLast(Comparator.naturalOrder()));
        return switch(order(sort)){
            case "cheap"->asc;
            case "expensive"->Comparator.comparing(TrackerData.Row::cost,Comparator.nullsLast(Comparator.reverseOrder()));
            case "name"->Comparator.comparing(TrackerData.Row::name,String.CASE_INSENSITIVE_ORDER);
            case "mp"->Comparator.comparing(TrackerData.Row::efficiency,Comparator.nullsLast(Comparator.naturalOrder()));
            case "gain"->Comparator.comparingInt(TrackerSort::gain).reversed().thenComparing(asc);
            case "closest"->Comparator.comparingInt(TrackerSort::level).reversed().thenComparingInt(TrackerSort::quantity).thenComparing(asc);
            case "quantity"->Comparator.comparingInt(TrackerSort::quantity).thenComparing(asc);
            case "savings"->Comparator.<TrackerData.Row>comparingDouble(r->savings(r,direct)).reversed().thenComparing(asc);
            case "rarity"->Comparator.<TrackerData.Row>comparingInt(r->rarity(r.rarity())).reversed().thenComparing(asc);
            default->(a,b)->0;
        };
    }
}
