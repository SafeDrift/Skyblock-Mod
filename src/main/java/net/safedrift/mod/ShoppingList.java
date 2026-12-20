package net.safedrift.mod;

import java.util.*;

/** Local shopping intent. All purchase events are observations, never outgoing transactions. */
final class ShoppingList {
    record Scope(String player,String profile,String mode) {
        static Scope of(TrackerData.Snapshot s){return s==null?null:new Scope(s.player().toLowerCase(Locale.ROOT),s.profile(),s.mode());}
    }
    record Entry(String key,String group,String section,String target,TrackerData.Purchase purchase,long quoteTime,int left,long completedAt) {
        boolean done(){return left==0;}
        Entry progress(int n,long now){int r=Math.max(0,left-n);return new Entry(key,group,section,target,purchase,quoteTime,r,r==0?now:0);}
        Double remainingCost(){return purchase.cost()==null?null:purchase.cost()*left/purchase.quantity();}
    }
    record Product(String key,List<Entry> lines) {
        Entry first(){return lines.getFirst();}
        TrackerData.Purchase purchase(){return first().purchase();}
        int left(){return lines.stream().mapToInt(Entry::left).sum();}
        int initial(){return lines.stream().mapToInt(e->e.purchase().quantity()).sum();}
        boolean done(){return left()==0;}
        long stamp(){return lines.stream().mapToLong(Entry::quoteTime).min().orElse(0);}
        boolean partialPrice(){return lines.stream().anyMatch(e->!e.done()&&e.remainingCost()==null);}
        double knownCost(){return lines.stream().map(Entry::remainingCost).filter(Objects::nonNull).mapToDouble(Double::doubleValue).sum();}
        Double total(){return partialPrice()?null:knownCost();}
        String target(){return lines.stream().map(Entry::target).distinct().count()==1?first().target():lines.stream().map(Entry::target).distinct().count()+" upgrades";}
        Entry next(){return lines.stream().filter(e->!e.done()).findFirst().orElse(null);}
    }
    record Completion(Product product,int amount,boolean finished,boolean allFinished){}
    private static final class State {
        final LinkedHashMap<String,Entry> entries=new LinkedHashMap<>();
        final Set<String> completedKeys=new HashSet<>();
        int completed=0;
    }
    private final Map<Scope,State> scopes=new LinkedHashMap<>();
    private Scope scope;
    private Entry focus;
    private boolean shown;
    private long revision;
    void bind(TrackerData.Snapshot snapshot){
        Scope next=Scope.of(snapshot);
        if(!Objects.equals(scope,next)){scope=next;focus=null;shown=false;revision++;}
    }
    boolean bound(TrackerData.Snapshot snapshot){return scope!=null&&scope.equals(Scope.of(snapshot));}
    private State state(){
        if(scope==null)return new State();
        if(!scopes.containsKey(scope)&&scopes.size()>=12)scopes.remove(scopes.keySet().iterator().next());
        return scopes.computeIfAbsent(scope,v->new State());
    }
    private LinkedHashMap<String,Entry> current(){return state().entries;}
    List<Entry> entries(){return List.copyOf(current().values());}
    static String productKey(Entry e){
        var p=e.purchase();
        // Do not combine differently priced/qualified exact AH listings into one supposedly identical purchase.
        return p.market()+":"+p.id()+":"+p.rarity()+(p.market().equals("auction")&&!p.auctionId().isBlank()?":"+p.auctionId():"");
    }
    List<Product> products(){
        var groups=new LinkedHashMap<String,List<Entry>>();
        for(var e:entries())groups.computeIfAbsent(productKey(e),k->new ArrayList<>()).add(e);
        return groups.entrySet().stream().map(e->new Product(e.getKey(),List.copyOf(e.getValue()))).toList();
    }
    Product product(String key){return products().stream().filter(p->p.key().equals(key)).findFirst().orElse(null);}
    Entry focus(){return focus==null?null:current().getOrDefault(focus.key(),focus);}
    boolean shown(){return shown;}
    long revision(){return revision;}
    void showQueue(){focus=null;shown=!current().isEmpty();revision++;}
    void hide(){if(shown){shown=false;revision++;}}
    void focus(Entry e){focus=e;shown=e!=null;revision++;}
    int remaining(){return (int)products().stream().filter(e->!e.done()).count();}
    int completed(){return state().completed;}
    private static String group(String section,TrackerData.Row row){return section+":"+row.id()+":"+row.action();}
    private static String key(String group,int index,TrackerData.Purchase p){return group+":"+index+":"+p.id()+":"+p.market();}
    private boolean alternativeAlreadyQueued(String section,TrackerData.Row row){
        if(!section.equals("attributes"))return false;
        String prefix=section+":"+row.id()+":",requested=group(section,row);
        return entries().stream().anyMatch(e->!e.done()&&e.group().startsWith(prefix)&&!e.group().equals(requested));
    }
    int add(String section,TrackerData.Row row,long stamp){
        if(scope==null||row.complete()||row.shopping().isEmpty()||alternativeAlreadyQueued(section,row))return 0;
        var entries=current();var group=group(section,row);var pending=new ArrayList<Entry>();int i=0;
        if(entries.isEmpty()){state().completed=0;state().completedKeys.clear();}
        for(var p:row.shopping()){
            String key=key(group,i++,p);
            if(!entries.containsKey(key)&&!state().completedKeys.contains(key))pending.add(new Entry(key,group,section,row.name(),p,stamp,p.quantity(),0));
        }
        if(entries.size()+pending.size()>200)return 0;
        for(var e:pending)entries.put(e.key(),e);
        if(!pending.isEmpty()){shown=true;revision++;}
        return pending.size();
    }
    Entry single(String section,TrackerData.Row row,long stamp){
        if(scope==null||row.complete()||row.shopping().size()!=1||alternativeAlreadyQueued(section,row))return null;
        var p=row.shopping().getFirst();var group=group(section,row);
        return current().getOrDefault(key(group,0,p),new Entry(key(group,0,p),group,section,row.name(),p,stamp,p.quantity(),0));
    }
    void addFocus(){
        if(focus==null||scope==null)return;var map=current();
        if(map.size()>=200||map.containsKey(focus.key()))return;
        if(map.isEmpty()){state().completed=0;state().completedKeys.clear();}
        map.put(focus.key(),focus);revision++;
    }
    Entry get(String key){return current().get(key);}
    Completion completeProduct(String key,int count,long now){
        var p=product(key);if(p==null||count<1||p.done())return null;
        int used=0;
        for(var e:p.lines()){
            int n=Math.min(e.left(),count-used);if(n<=0)continue;
            Entry updated=e.progress(n,now);current().put(e.key(),updated);if(updated.done())state().completedKeys.add(e.key());used+=n;
        }
        var updated=product(key);boolean finished=updated.done();
        if(finished){state().completed++;for(var e:updated.lines())state().completedKeys.add(e.key());}
        revision++;
        return new Completion(updated,used,finished,remaining()==0);
    }
    Completion completeManual(String key,long now){
        var p=product(key);return p==null?null:completeProduct(key,p.left(),now);
    }
    void removeProduct(String key){
        var p=product(key);if(p==null)return;
        for(var e:p.lines())current().remove(e.key());
        if(focus!=null&&productKey(focus).equals(key))focus=null;
        if(current().isEmpty()&&focus==null)shown=false;
        revision++;
    }
    // Legacy methods are used by the recovery workspace/headless checks; completion is now one-way.
    void remove(String key){Entry e=current().get(key);if(e!=null)removeProduct(productKey(e));}
    void clearDone(){prune(Long.MAX_VALUE);}
    void prune(long now){
        boolean changed=false;var it=current().entrySet().iterator();
        while(it.hasNext()){
            var e=it.next().getValue();
            if(e.done()&&now-e.completedAt()>=420){if(focus!=null&&focus.key().equals(e.key()))focus=null;it.remove();changed=true;}
        }
        if(changed){if(current().isEmpty()&&focus==null)shown=false;revision++;}
    }
    static boolean fresh(long stamp,long now){return stamp>0&&now>=stamp&&now-stamp<=900;}
    static String command(Entry e,long now,boolean exact){
        if(e==null||e.done())return null;
        return MarketAction.purchaseCommand(e.purchase(),exact&&fresh(e.quoteTime(),now));
    }
}
