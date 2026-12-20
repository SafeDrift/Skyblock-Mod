package net.safedrift.mod;
import java.util.*;

final class NotificationCenter {
    enum Kind {
        SUCCESS("Completed","#77dfaa"), INFO("SafeDrift","#70d8f4"), WARNING("Attention","#edbe64"), ERROR("Connection","#ff8787"), MILESTONE("Milestone","#c8a3ff");
        final String label,color;Kind(String label,String color){this.label=label;this.color=color;}
    }
    record Notice(long id,Kind kind,String title,String detail,TrackerData.Purchase item,String section,long start,long duration){}
    private final ArrayDeque<Notice> history=new ArrayDeque<>();
    private final ArrayList<Notice> active=new ArrayList<>();
    private long id;
    Notice post(Kind kind,String title,String detail,TrackerData.Purchase item,String section,long now,long duration,boolean visible){
        var n=new Notice(++id,kind,title,detail,item,section,now,duration);
        history.addFirst(n);while(history.size()>100)history.removeLast();
        if(visible){active.add(n);while(active.size()>4)active.removeFirst();}
        return n;
    }
    List<Notice> active(long now){active.removeIf(n->now-n.start()>n.duration()+220);return List.copyOf(active);}
    List<Notice> history(){return List.copyOf(history);}
    void clearHistory(){history.clear();}
    void clearActive(){active.clear();}
    void reset(){clearActive();clearHistory();}
}
