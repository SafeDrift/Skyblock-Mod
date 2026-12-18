package net.safedrift.mod;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import static net.safedrift.mod.Theme.*;

final class WorkspaceScreen extends Screen {
    enum Tab {OVERVIEW("Overview"),ACCESSORIES("Accessories"),ATTRIBUTES("Attributes"),PETS("Pets"),SETTINGS("Settings");final String label;Tab(String s){label=s;}}
    private Tab tab=Tab.OVERVIEW;
    private String query="",notice="";
    private boolean all=false,sort=false;
    private int scroll=0,side,x,left,right,tableY;
    private EditBox search,endpoint;
    private TrackerData.Row detail;
    private List<TrackerData.Row> visible=List.of();
    WorkspaceScreen(){super(Component.literal("SafeDrift"));}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float d){}
    private boolean trackerTab(){return tab==Tab.ACCESSORIES||tab==Tab.ATTRIBUTES||tab==Tab.PETS;}
    private String sectionKey(){return tab.name().toLowerCase(Locale.ROOT);}
    private void switchTo(Tab t){tab=t;query="";scroll=0;detail=null;notice="";rebuild();}
    private void rebuild(){clearWidgets();init();}
    @Override protected void init(){
        side=width<420?88:112;x=side+9;left=x;right=width-10;
        search=null;endpoint=null;
        int y=49;
        for(Tab t:Tab.values()){
            if(t==Tab.SETTINGS)y=Math.max(y+7,height-58);
            action(6,y,side-12,20,t.label,t==tab,()->switchTo(t));y+=23;
        }
        action(width-31,6,25,20,"×",false,this::onClose);
        if(tab==Tab.SETTINGS){
            int fieldWidth=Math.max(80,right-left);
            endpoint=new EditBox(font,left,76,fieldWidth,20,Component.literal("SafeDrift HTTPS API URL"));endpoint.setMaxLength(512);endpoint.setValue(SafeDriftClient.config.endpoint);addRenderableWidget(endpoint);
            action(left,101,Math.min(116,fieldWidth),20,"Save & enable",true,()->{
                try{
                    String e=endpoint.getValue().strip();Config.validate(e);SafeDriftClient.config.endpoint=e;SafeDriftClient.config.enabled=true;
                    boolean saved=SafeDriftClient.config.save();SafeDriftClient.tracker.clear();
                    if(SafeDriftClient.hypixel(minecraft))SafeDriftClient.tracker.tick(SafeDriftClient.username(minecraft),SafeDriftClient.config,false);
                    notice=saved?"Connected settings saved.":"Enabled for this session; config write failed.";
                }catch(Exception ex){notice="Enter a valid HTTPS mod API endpoint.";}
            });
            action(Math.min(right-65,left+122),101,65,20,"Disable",false,()->{SafeDriftClient.config.enabled=false;boolean ok=SafeDriftClient.config.save();SafeDriftClient.tracker.clear();notice=ok?"Automatic sync disabled.":"Disabled in memory only; config write failed.";});
            action(left,150,Math.min(135,fieldWidth),20,"Toggle profile HUD",SafeDriftClient.config.hud,()->{SafeDriftClient.config.hud=!SafeDriftClient.config.hud;notice=SafeDriftClient.config.save()?"HUD "+(SafeDriftClient.config.hud?"enabled":"disabled"):"HUD changed; config write failed.";rebuild();});
            action(left,173,Math.min(78,fieldWidth),20,"HUD left",false,()->moveHud(-12,0));
            if(fieldWidth>=170)action(left+82,173,78,20,"HUD right",false,()->moveHud(12,0));
            action(left,196,Math.min(78,fieldWidth),20,"HUD up",false,()->moveHud(0,-12));
            if(fieldWidth>=170)action(left+82,196,78,20,"HUD down",false,()->moveHud(0,12));
        }else{
            action(Math.max(left,right-61),36,61,18,"Refresh",false,()->{
                if(SafeDriftClient.hypixel(minecraft))SafeDriftClient.tracker.requestRefresh(SafeDriftClient.username(minecraft),SafeDriftClient.config);
                notice="Refresh is rate limited; opening the workspace can update data.";
            });
            if(trackerTab()){
                int fw=right-left;
                search=new EditBox(font,left,89,Math.max(45,fw-128),19,Component.literal("Filter upgrades"));
                search.setMaxLength(80);search.setValue(query);search.setResponder(s->{query=s;scroll=0;detail=null;});addRenderableWidget(search);
                action(right-123,89,61,19,all?"Show missing":"Show all",false,()->{all=!all;scroll=0;detail=null;rebuild();});
                action(right-58,89,58,19,sort?"Name sort":"Plan sort",false,()->{sort=!sort;scroll=0;detail=null;rebuild();});
            }else if(!SafeDriftClient.config.enabled){
                action(left,93,102,20,"Connect tracker",true,()->switchTo(Tab.SETTINGS));
            }
        }
    }
    private void moveHud(int dx,int dy){Config c=SafeDriftClient.config;c.hudX=Math.max(0,Math.min(width-150,c.hudX+dx));c.hudY=Math.max(0,Math.min(height-31,c.hudY+dy));notice=c.save()?"HUD position saved.":"HUD position changed; config write failed.";}
    private void action(int bx,int by,int bw,int bh,String label,boolean selected,Runnable run){addRenderableWidget(new Action(bx,by,bw,bh,label,selected,run));}
    private class Action extends AbstractWidget{
        final boolean selected;final Runnable run;
        Action(int x,int y,int w,int h,String label,boolean selected,Runnable run){super(w,h,x,y,Component.literal(label));this.selected=selected;this.run=run;}
        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g,int mx,int my,float d){
            boolean hover=isHoveredOrFocused();g.fill(getX(),getY(),getX()+width,getY()+height,selected?SELECTED:hover?0xff30343b:SURFACE);
            if(selected)g.fill(getX(),getY(),getX()+2,getY()+height,ACCENT);
            g.outline(getX(),getY(),width,height,hover?ACCENT:BORDER);
            String label=font.plainSubstrByWidth(getMessage().getString(),width-5);
            g.text(font,label,getX()+(width-font.width(label))/2,getY()+(height-8)/2,selected?ACCENT:TEXT,false);
        }
        @Override public void onClick(MouseButtonEvent e,boolean dbl){run.run();}
        @Override public boolean keyPressed(KeyEvent e){if(isFocused()&&(e.key()==InputConstants.KEY_RETURN||e.key()==InputConstants.KEY_SPACE)){run.run();return true;}return false;}
        @Override protected void updateWidgetNarration(NarrationElementOutput out){defaultButtonNarrationText(out);}
    }
    private void txt(GuiGraphicsExtractor g,String text,int xx,int yy,int color,int max){
        if(max<=0||text==null)return;String t=font.width(text)<=max?text:font.plainSubstrByWidth(text,Math.max(0,max-font.width("…")))+"…";
        g.text(font,t,xx,yy,color,false);
    }
    private void panel(GuiGraphicsExtractor g,int x,int y,int w,int h){if(w>0&&h>0){g.fill(x,y,x+w,y+h,SURFACE);g.outline(x,y,w,h,BORDER);}}
    private void metric(GuiGraphicsExtractor g,TrackerData.Metric m,int x,int y,int w,int h){
        panel(g,x,y,w,h);txt(g,m.label(),x+5,y+5,MUTED,w-10);txt(g,m.value(),x+5,y+18,ACCENT,w-10);
    }
    private void wrapped(GuiGraphicsExtractor g,String value,int xx,int yy,int max,int maxLines,int color){
        String remaining=value;
        for(int i=0;i<maxLines&&!remaining.isBlank();i++){
            String part=font.plainSubstrByWidth(remaining,max);if(part.isEmpty())return;
            if(part.length()<remaining.length()&&part.lastIndexOf(' ')>0)part=part.substring(0,part.lastIndexOf(' '));
            txt(g,part,xx,yy+i*11,color,max);remaining=remaining.substring(part.length()).stripLeading();
        }
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){
        g.fill(0,0,width,height,BG);g.fill(0,0,side,height,SIDE);g.fill(side,0,side+1,height,BORDER);
        g.fill(0,0,width,30,SIDE);g.fill(0,29,width,30,BORDER);
        g.fill(8,8,11,22,ACCENT);txt(g,"SafeDrift",16,8,ACCENT,side-20);
        txt(g,"SKYBLOCK WORKSPACE",16,19,MUTED,Math.max(0,side-20));
        txt(g,tab.label,left,11,TEXT,right-left-35);
        var tr=SafeDriftClient.tracker;var d=tr.data;
        txt(g,"v0.1.1",8,height-15,MUTED,side-12);
        if(tab==Tab.SETTINGS){
            txt(g,"Tracker connection",left,39,TEXT,right-left);
            wrapped(g,"The signed-in username is sent only to this HTTPS tracker while connected to Hypixel. No API key or game token is sent.",left,51,right-left,2,MUTED);
            txt(g,"Automatic sync: "+(SafeDriftClient.config.enabled?"Enabled":"Disabled"),left,126,SafeDriftClient.config.enabled?GREEN:YELLOW,right-left);
            txt(g,"Profile HUD · position "+SafeDriftClient.config.hudX+", "+SafeDriftClient.config.hudY,left,137,TEXT,right-left);
        }else{
            txt(g,SafeDriftClient.username(minecraft)+(d!=null?" / "+d.profile():" / Profile pending"),left,39,TEXT,right-left-66);
            String status=!SafeDriftClient.config.enabled?"Tracking disabled":!SafeDriftClient.hypixel(minecraft)?"Connect to Hypixel":tr.status;
            if(d!=null&&!status.equals("Synced"))status+=" · showing cached data";
            txt(g,status,left,54,tr.status.equals("Synced")?GREEN:YELLOW,right-left);
            if(d!=null){long age=Math.max(0,System.currentTimeMillis()/1000-d.refreshedAt());txt(g,"Selected profile · "+age/60+"m ago · "+d.mode(),left,66,MUTED,right-left);}
            else txt(g,"Automatic account and profile detection",left,66,MUTED,right-left);
            if(tab==Tab.OVERVIEW){
                if(d==null){
                    if(SafeDriftClient.hypixel(minecraft))txt(g,"Observed inventory item IDs: "+SafeDriftClient.observed.count()+" (not full ownership)",left,124,MUTED,right-left);
                    if(SafeDriftClient.config.enabled)wrapped(g,"Profile data will appear when the independent tracker connects. Join Hypixel and open SafeDrift.",left,92,right-left,3,MUTED);
                }else{
                    var s=d.sections().get("overview");int cols=right-left>=300?3:2;int w=(right-left-4*(cols-1))/cols;
                    int j=0;g.enableScissor(left,83,right,height-18);
                    for(var m:s.metrics()){int row=j/cols,col=j%cols;metric(g,m,left+col*(w+4),83+row*34-scroll,w,31);j++;}
                    wrapped(g,s.note(),left,86+((j+cols-1)/cols)*34-scroll,right-left,4,MUTED);
                    g.disableScissor();
                }
            } else {
                TrackerData.Section s=d==null?null:d.sections().get(sectionKey());
                if(s!=null){
                    String metrics=String.join("  •  ",s.metrics().stream().limit(2).map(m->m.label()+": "+m.value()).toList());
                    txt(g,metrics,left,78,MUTED,right-left);
                }
                renderTable(g,mx,my,s);
            }
        }
        if(!notice.isBlank())txt(g,notice,left,height-12,ACCENT,right-left);
        super.extractRenderState(g,mx,my,delta);
    }
    private void renderTable(GuiGraphicsExtractor g,int mx,int my,TrackerData.Section s){
        if(s==null){txt(g,"Waiting for profile data",left,119,MUTED,right-left);return;}
        txt(g,s.note(),left,112,YELLOW,right-left);
        if(detail!=null){
            panel(g,left,124,right-left,Math.max(1,height-140));txt(g,"‹ Back  /  "+detail.name(),left+5,129,ACCENT,right-left-80);
            if(MarketAction.command(detail.auctionId(),detail.bazaarSearch())!=null&&!detail.complete()){g.fill(right-70,125,right-3,140,SELECTED);g.outline(right-70,125,67,15,ACCENT);txt(g,"Open item",right-66,129,ACCENT,62);}
            txt(g,detail.action()+" · "+detail.progress()+" · "+TrackerData.coins(detail.cost()),left+5,142,TEXT,right-left-10);
            g.enableScissor(left+4,154,right-4,Math.max(155,height-18));
            int yy=156-scroll;for(String d:detail.details()){wrapped(g,d,left+5,yy,right-left-10,2,MUTED);yy+=23;}
            if(detail.details().isEmpty())txt(g,"No additional route details.",left+5,yy,MUTED,right-left-10);
            g.disableScissor();return;
        }
        var stream=s.rows().stream().filter(r->(all||!r.complete())&&(r.name()+" "+r.action()+" "+r.rarity()).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)));
        if(sort)stream=stream.sorted(Comparator.comparing(TrackerData.Row::name,String.CASE_INSENSITIVE_ORDER));
        visible=stream.toList();
        int costX=right-59;tableY=139;g.fill(left,123,right,138,SIDE);
        txt(g,"Upgrade / action",left+5,127,MUTED,costX-left-7);txt(g,"Coins",costX,127,MUTED,right-costX-2);
        int maxScroll=Math.max(0,visible.size()*27-Math.max(0,height-18-tableY));scroll=Math.max(0,Math.min(scroll,maxScroll));
        if(height-18<=tableY)return;
        g.enableScissor(left,tableY,right,height-18);
        for(int i=0;i<visible.size();i++){
            int yy=tableY+i*27-scroll;if(yy+26<tableY||yy>=height-18)continue;var r=visible.get(i);
            boolean hover=mx>=left&&mx<right&&my>=Math.max(yy,tableY)&&my<yy+26;
            g.fill(left,yy,right,yy+26,hover?SELECTED:(i%2==0?SURFACE:SIDE));
            g.fill(left,yy+4,left+2,yy+22,Theme.rarity(r.rarity()));
            g.item(SafeDriftClient.observed.icon(r.id(),sectionKey()),left+4,yy+5);
            txt(g,r.name(),left+23,yy+4,Theme.rarity(r.rarity()),costX-left-27);
            txt(g,r.action()+(r.progress().isBlank()?"":" · "+r.progress()),left+23,yy+15,MUTED,costX-left-27);
            txt(g,TrackerData.coins(r.cost()),costX,yy+4,r.cost()==null?MUTED:YELLOW,right-costX-3);
            String sub=r.efficiency()!=null?TrackerData.coins(r.efficiency())+"/MP":r.cumulative()!=null?"Σ "+TrackerData.coins(r.cumulative()):"";
            txt(g,sub,costX,yy+15,MUTED,right-costX-3);
        }
        if(visible.isEmpty())txt(g,"No matching upgrades.",left+5,tableY+8,MUTED,right-left-10);
        g.disableScissor();
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick){
        if(super.mouseClicked(event,doubleClick))return true;
        if(event.button()!=0||!trackerTab()||event.x()<left||event.x()>=right)return false;
        if(detail!=null&&event.y()>=124&&event.y()<142){
            if(event.x()>=right-70&&!detail.complete()){String command=MarketAction.command(detail.auctionId(),detail.bazaarSearch());
                if(command!=null&&SafeDriftClient.hypixel(minecraft)&&minecraft.getConnection()!=null){minecraft.gui.setScreen(null);minecraft.getConnection().sendCommand(command);return true;}}
            detail=null;scroll=0;return true;}
        if(detail==null&&event.y()>=tableY&&event.y()<height-18){
            int i=(int)(event.y()-tableY+scroll)/27;
            if(i>=0&&i<visible.size()){detail=visible.get(i);scroll=0;return true;}
        }return false;
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical){
        if(mx<left||tab==Tab.SETTINGS)return super.mouseScrolled(mx,my,horizontal,vertical);
        scroll=Math.max(0,scroll-(int)(vertical*27));if(detail!=null)scroll=Math.min(scroll,Math.max(0,detail.details().size()*23-(height-174)));
        if(tab==Tab.OVERVIEW&&SafeDriftClient.tracker.data!=null){int cols=right-left>=300?3:2;int count=SafeDriftClient.tracker.data.sections().get("overview").metrics().size();scroll=Math.min(scroll,Math.max(0,83+((count+cols-1)/cols)*34+45-height));}
        return true;
    }
    @Override public void onClose(){minecraft.gui.setScreen(null);}
}
