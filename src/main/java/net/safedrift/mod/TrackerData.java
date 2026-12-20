package net.safedrift.mod;

import com.google.gson.*;
import java.util.*;

final class TrackerData {
    record Metric(String label,String value){}
    record Icon(String material,String model,String texture) {
        static final Icon EMPTY=new Icon("","","");
    }
    record Purchase(String id,String name,String market,int quantity,String rarity,Double cost,String auctionId,Icon icon,String attributeCode) {
        Row asRow(){return new Row(id,name,rarity,"Purchase","×"+quantity,cost,null,null,false,List.of(),auctionId,market.equals("bazaar")?name:"",icon,attributeCode,List.of());}
    }
    record Row(String id,String name,String rarity,String action,String progress,Double cost,Double efficiency,Double cumulative,boolean complete,List<String> details,String auctionId,String bazaarSearch,Icon icon,String attributeCode,List<Purchase> shopping){}
    record Completion(int completed,int total,String basis) {}
    record Section(String note,List<Metric> metrics,List<Row> rows,Completion completion,List<Row> directRows) {
        Section(String note,List<Metric> metrics,List<Row> rows,Completion completion){this(note,metrics,rows,completion,null);}
    }
    record Snapshot(String player,String profile,String mode,long refreshedAt,Map<String,Section> sections,String serviceVersion){}
    static String str(JsonObject o,String k,String fallback){
        try {JsonElement j=o.get(k);if(j==null||j.isJsonNull()||!j.isJsonPrimitive())return fallback;
            String s=j.getAsString().replaceAll("[\\p{Cntrl}§]"," ").strip();return s.length()>240?s.substring(0,240):s;}
        catch(Exception e){return fallback;}
    }
    static Double number(JsonObject o,String k){
        try{JsonElement j=o.get(k);if(j==null||!j.isJsonPrimitive()||!j.getAsJsonPrimitive().isNumber())return null;
            double d=j.getAsDouble();return Double.isFinite(d)&&d>=0&&d<=1e18?d:null;}catch(Exception e){return null;}
    }
    static boolean bool(JsonObject o,String k){return o.has(k)&&o.get(k).isJsonPrimitive()&&o.get(k).getAsJsonPrimitive().isBoolean()&&o.get(k).getAsBoolean();}
    static Icon icon(JsonObject row){
        if(!row.has("icon")||!row.get("icon").isJsonObject())return Icon.EMPTY;
        var o=row.getAsJsonObject("icon");
        String mat=str(o,"material",""),model=str(o,"model",""),texture=str(o,"texture","");
        if(!mat.matches("[A-Z0-9_]{1,100}"))mat="";
        if(!model.matches("(?:minecraft|hypixel_skyblock):[a-z0-9_./-]{1,160}")||model.contains(".."))model="";
        if(!texture.matches("[a-f0-9]{32,64}"))texture="";
        return new Icon(mat,model,texture);
    }
    static String attributeCode(JsonObject row){
        String code=str(row,"attribute_code","");
        return code.matches("[CUREL][0-9]{1,4}")?code:"";
    }
    static List<Purchase> shopping(JsonObject row){
        if(!row.has("shopping")||!row.get("shopping").isJsonArray())return List.of();
        var arr=row.getAsJsonArray("shopping");if(arr.size()>100)return List.of();
        var out=new ArrayList<Purchase>();
        for(JsonElement el:arr){
            if(!el.isJsonObject())return List.of();
            JsonObject p=el.getAsJsonObject();String id=str(p,"id",""),name=str(p,"name",""),market=str(p,"market",""),auction=str(p,"auction_id","");
            Double q=number(p,"quantity");
            if(!id.matches("[A-Z0-9_:-]{1,100}")||q==null||q<1||q>100000||q!=Math.floor(q)||!MarketAction.validName(name)||!Set.of("auction","bazaar").contains(market))return List.of();
            if(!auction.isBlank()&&!MarketAction.validAuction(auction))return List.of();
            if(market.equals("bazaar")&&!auction.isBlank())return List.of();
            out.add(new Purchase(id,name,market,q.intValue(),str(p,"rarity",""),number(p,"cost"),auction,icon(p),attributeCode(p)));
        }
        return List.copyOf(out);
    }
    static List<Row> parseRows(JsonArray array){
        List<Row> rows=new ArrayList<>();
        for(JsonElement el:array){
                if(rows.size()>=1500)break;if(!el.isJsonObject())continue;JsonObject r=el.getAsJsonObject();
                List<String> details=new ArrayList<>();
                if(r.has("details")&&r.get("details").isJsonArray())for(JsonElement d:r.getAsJsonArray("details")){
                    if(details.size()>=100)break;if(d.isJsonPrimitive()){String st=d.getAsString().replaceAll("[\\p{Cntrl}§]"," ");details.add(st.substring(0,Math.min(240,st.length())));}
                }
                rows.add(new Row(str(r,"id",""),str(r,"name","Unknown"),str(r,"rarity",""),str(r,"action","Unavailable"),
                    str(r,"progress",""),number(r,"cost"),number(r,"efficiency"),number(r,"cumulative"),bool(r,"complete"),List.copyOf(details),str(r,"auction_id",""),str(r,"bazaar_search",""),icon(r),attributeCode(r),shopping(r)));
            }
        return List.copyOf(rows);
    }
    static Snapshot parse(String raw,String expected){
        JsonObject root=JsonParser.parseString(raw).getAsJsonObject();
        if(!"1".equals(str(root,"schema","")))throw new IllegalArgumentException("Incompatible tracker API");
        String player=str(root,"player","");
        if(!player.equalsIgnoreCase(expected))throw new IllegalArgumentException("Profile identity mismatch");
        String profile=str(root,"profile","");
        if(profile.isBlank())throw new IllegalArgumentException("Missing selected profile");
        Map<String,Section> sections=new LinkedHashMap<>();
        JsonObject ss=root.getAsJsonObject("sections");
        for(String name:List.of("overview","accessories","attributes","pets")){
            JsonObject s=ss.has(name)&&ss.get(name).isJsonObject()?ss.getAsJsonObject(name):new JsonObject();
            List<Metric> metrics=new ArrayList<>(); List<Row> rows=new ArrayList<>();
            if(s.has("metrics")&&s.get("metrics").isJsonArray())for(JsonElement el:s.getAsJsonArray("metrics")){
                if(metrics.size()>=24)break;if(!el.isJsonObject())continue;JsonObject m=el.getAsJsonObject();
                metrics.add(new Metric(str(m,"label","Metric"),str(m,"value","Unavailable")));
            }
            if(s.has("rows")&&s.get("rows").isJsonArray())rows.addAll(parseRows(s.getAsJsonArray("rows")));
            Completion completion=null;
            if(s.has("completion")&&s.get("completion").isJsonObject()){
                JsonObject v=s.getAsJsonObject("completion");
                Double done=number(v,"completed"),total=number(v,"total");
                String basis=str(v,"basis","");
                if(done!=null&&total!=null&&done==Math.floor(done)&&total==Math.floor(total)&&done<=total&&total>0&&total<=10000&&!basis.isBlank())
                    completion=new Completion(done.intValue(),total.intValue(),basis);
            }
            sections.put(name,new Section(str(s,"note","Tracker section unavailable."),List.copyOf(metrics),List.copyOf(rows),completion,s.has("direct_rows")&&s.get("direct_rows").isJsonArray()?parseRows(s.getAsJsonArray("direct_rows")):null));
        }
        Double stamp=number(root,"refreshed_at");
        if(stamp==null||stamp<1||stamp>System.currentTimeMillis()/1000.0+300)throw new IllegalArgumentException("Invalid profile timestamp");
        return new Snapshot(player,profile,str(root,"mode","unknown"),stamp.longValue(),Map.copyOf(sections),str(root,"service_version",""));
    }
    static String coins(Double n){
        if(n==null)return "—";
        double v=n;String suffix="";
        if(n>=1e9){v=n/1e9;suffix="b";}else if(n>=1e6){v=n/1e6;suffix="m";}else if(n>=1e3){v=n/1e3;suffix="k";}
        return String.format(Locale.ROOT,v>=100||suffix.isEmpty()?"%.0f":"%.2f",v).replaceAll("(\\.\\d*?)0+$","$1").replaceAll("\\.$","")+suffix;
    }
}
