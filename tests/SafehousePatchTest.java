package net.safedrift.mod;
import java.util.*;
import com.google.gson.JsonParser;
public final class SafehousePatchTest {
    public static void main(String[] args){
        var arr=JsonParser.parseString("[{\"id\":\"SHARD_A\",\"name\":\"A Shard\",\"progress\":\"9/10 · 12 needed\",\"cost\":550,\"action\":\"Fuse\",\"rarity\":\"RARE\"},{\"id\":\"SHARD_B\",\"name\":\"B Shard\",\"progress\":\"8/10 · 3 needed\",\"cost\":20,\"action\":\"Purchase\",\"rarity\":\"COMMON\"},{\"id\":\"SHARD_C\",\"name\":\"C Shard\",\"progress\":\"10/10 · 0 needed\",\"complete\":true}]").getAsJsonArray();
        var rows=TrackerData.parseRows(arr);var a=rows.get(0);var b=rows.get(1);var c=rows.get(2);
        assert TrackerSort.comparator("closest",Map.of()).compare(a,b)<0;
        assert TrackerSort.comparator("cheap",Map.of()).compare(a,b)>0;
        assert TrackerSort.comparator("expensive",Map.of()).compare(a,c)<0;
        assert TrackerSort.comparator("quantity",Map.of()).compare(a,b)>0;
        assert !TrackerSort.matches(c,Set.of("missing"),"");
        assert TrackerSort.matches(a,Set.of("missing","RARE","fuse"),"");
        assert !TrackerSort.matches(b,Set.of("missing","RARE","fuse"),"");
        assert TrackerSort.matches(c,Set.of("owned"),"");
        assert TrackerSort.clean(Set.of("nope","owned")).equals(Set.of("owned"));
        assert TrackerSort.clean(null).equals(Set.of("missing"));
        assert TrackerSort.savings(a,Map.of("SHARD_A",a))==0;
        assert BazaarQuantity.matchesTitle("Arachne Shard ➜ Instant Buy","Arachne Shard");
        assert !BazaarQuantity.matchesTitle("Tarantula Shard ➜ Instant Buy","Arachne Shard");
        assert !BazaarQuantity.matchesTitle("Other Arachne Shards ➜ Instant Buy","Arachne Shard");
        assert BazaarQuantity.validSign(new String[]{"","^^^^^^^^^^^^","Enter amount","to order"},0);
        assert !BazaarQuantity.validSign(new String[]{"100","^^^^^^^^^^^^","Enter amount","to order"},0);
        assert !BazaarQuantity.validSign(new String[]{"","^^^^^^^^^^^^","Enter price","per unit"},0);
        assert !BazaarQuantity.validSign(new String[]{"","^^^^^^^^^^^^","Enter amount","to order"},1);
        String json="{\"schema\":1,\"player\":\"SafeDrift\",\"profile\":\"Orange\",\"refreshed_at\":"+System.currentTimeMillis()/1000+",\"sections\":{\"attributes\":{\"rows\":"+arr+",\"direct_rows\":["+arr.get(1)+"]}}}";
        var sec=TrackerData.parse(json,"SafeDrift").sections().get("attributes");
        assert sec.rows().size()==3&&sec.directRows().size()==1;
        assert TrackerData.parse(json.replace(",\"direct_rows\":["+arr.get(1)+"]",""),"SafeDrift").sections().get("attributes").directRows()==null;
        assert Config.fromSources("{\"includeFusing\":false,\"prefillQuantity\":false,\"trackerSort\":{\"attributes\":\"closest\"}}",null).trackerSort.get("attributes").equals("closest");
        System.out.println("Tracker sorting, combined filters, independent direct plan, preferences and strict sign prefill guards passed");
    }
}
