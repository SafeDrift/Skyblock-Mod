package net.safedrift.mod;

import java.util.*;

/** Client-only shopping intent. No purchasing, menu automation, or identity transmission. */
final class ShoppingList {
    record Scope(String player,String profile,String mode) {
        static Scope of(TrackerData.Snapshot s){return s==null?null:new Scope(s.player().toLowerCase(Locale.ROOT),s.profile(),s.mode());}
    }
    record Entry(String key,String group,String section,String target,TrackerData.Purchase purchase,long quoteTime,boolean done) {
        Entry completed(boolean value){return new Entry(key,group,section,target,purchase,quoteTime,value);}
    }
    private final Map<Scope,LinkedHashMap<String,Entry>> scopes=new LinkedHashMap<>();
    private Scope scope;
    private Entry focus;
    private boolean shown;
    private long revision;
    void bind(TrackerData.Snapshot snapshot){
        Scope next=Scope.of(snapshot);
        if(!Objects.equals(scope,next)){scope=next;focus=null;shown=false;revision++;}
    }
    boolean bound(TrackerData.Snapshot snapshot){return scope!=null&&scope.equals(Scope.of(snapshot));}
    private LinkedHashMap<String,Entry> current(){
        if(scope==null)return new LinkedHashMap<>();
        if(!scopes.containsKey(scope)&&scopes.size()>=12)scopes.remove(scopes.keySet().iterator().next());
        return scopes.computeIfAbsent(scope,v->new LinkedHashMap<>());
    }
    List<Entry> entries(){return List.copyOf(current().values());}
    Entry focus(){return focus;}
    boolean shown(){return shown;}
    long revision(){return revision;}
    void showQueue(){focus=null;shown=true;revision++;}
    void hide(){shown=false;revision++;}
    void focus(Entry e){focus=e;shown=e!=null;revision++;}
    int remaining(){return (int)current().values().stream().filter(e->!e.done()).count();}
    private static String group(String section,TrackerData.Row row){return section+":"+row.id()+":"+row.action();}
    private static String key(String group,int index,TrackerData.Purchase p){return group+":"+index+":"+p.id()+":"+p.market();}
    int add(String section,TrackerData.Row row,long stamp){
        if(scope==null||row.complete()||row.shopping().isEmpty())return 0;
        var entries=current();var group=group(section,row);
        var pending=new ArrayList<Entry>();int i=0;
        for(var p:row.shopping()){
            String key=key(group,i++,p);
            if(!entries.containsKey(key))pending.add(new Entry(key,group,section,row.name(),p,stamp,false));
        }
        if(entries.size()+pending.size()>200)return 0;
        for(var e:pending)entries.put(e.key(),e);
        if(!pending.isEmpty())revision++;
        return pending.size();
    }
    Entry single(String section,TrackerData.Row row,long stamp){
        if(scope==null||row.complete()||row.shopping().size()!=1)return null;
        var p=row.shopping().getFirst();var group=group(section,row);
        return new Entry(key(group,0,p),group,section,row.name(),p,stamp,false);
    }
    void addFocus(){if(focus==null||scope==null)return;var map=current();
        // Avoid adding the same direct purchase already present in its plan group.
        if(map.size()>=200||map.containsKey(focus.key()))return;
        map.put(focus.key(),focus);revision++;}
    Entry get(String key){return current().get(key);}
    void toggle(String key){Entry e=current().get(key);if(e!=null){current().put(key,e.completed(!e.done()));revision++;}}
    void remove(String key){if(current().remove(key)!=null)revision++;}
    void clearDone(){if(current().values().removeIf(Entry::done))revision++;}
    static boolean fresh(long stamp,long now){return stamp>0&&now>=stamp&&now-stamp<=900;}
    static String command(Entry e,long now,boolean exact){
        if(e==null||e.done())return null;
        return MarketAction.purchaseCommand(e.purchase(),exact&&fresh(e.quoteTime(),now));
    }
}
