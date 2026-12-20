package net.safedrift.mod;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.*;
import static net.safedrift.mod.Theme.*;

final class WorkspaceScreen extends Screen {
    enum Tab {OVERVIEW("Overview"),ACCESSORIES("Accessories"),ATTRIBUTES("Attributes"),PETS("Pets"),DEVELOPMENT("Development"),SETTINGS("Settings");final String label;Tab(String s){label=s;}}
    private Tab tab=Tab.OVERVIEW;
    private String query="",notice="";
    private boolean all=false,sort=false,overviewHasData;
    private int scroll=0,side,left,right,tableY,viewWidth,viewHeight;
    private WorkspaceLayout layout;
    private EditBox search;
    private SecretEditBox credential;
    private boolean ownerPaired;
    private TrackerData.Row detail;
    private List<TrackerData.Row> visible=List.of();
    WorkspaceScreen(){super(Component.literal("The Safehouse"));}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float d){}
    private boolean trackerTab(){return tab==Tab.ACCESSORIES||tab==Tab.ATTRIBUTES||tab==Tab.PETS;}
    private String sectionKey(){return tab.name().toLowerCase(Locale.ROOT);}
    private void switchTo(Tab t){
        if(t==Tab.DEVELOPMENT&&!OwnerDevelopmentClient.owner(SafeDriftClient.username(minecraft)))return;
        if(credential!=null)credential.setValue("");
        tab=t;query="";scroll=0;detail=null;visible=List.of();notice="";rebuild();
        if(t==Tab.DEVELOPMENT)SafeDriftClient.development.check(SafeDriftClient.username(minecraft),SafeDriftClient.config);
    }
    private void rebuild(){clearWidgets();init();}
    @Override protected void init(){
        layout=WorkspaceLayout.fit(width,height,minecraft.getWindow().getGuiScale());
        viewWidth=layout.width();viewHeight=layout.height();
        side=viewWidth<420?88:124;left=side+12;right=viewWidth-13;
        search=null;credential=null;
        boolean owner=OwnerDevelopmentClient.owner(SafeDriftClient.username(minecraft));
        if(!owner&&tab==Tab.DEVELOPMENT)tab=Tab.OVERVIEW;
        ownerPaired=SafeDriftClient.development.paired();
        overviewHasData=SafeDriftClient.tracker.data!=null;
        int y=45;
        for(Tab t:Tab.values()){
            if(t==Tab.DEVELOPMENT&&!owner)continue;
            if(t==Tab.SETTINGS)y=Math.max(y+3,viewHeight-49);
            action(8,y,side-16,22,t==Tab.DEVELOPMENT&&SafeDriftClient.development.needsKey()?"Development !":t.label,t==tab,()->switchTo(t));y+=26;
        }
        action(viewWidth-31,6,25,20,"×",false,this::onClose);
        if(tab==Tab.DEVELOPMENT){
            if(SafeDriftClient.config.serviceAvailable()){
                int fieldW=Math.min(420,right-left)-16;
                credential=new SecretEditBox(font,left+8,105,fieldW,20,ownerPaired?"Development key":"Owner pairing token");
                credential.setHint(Component.literal(ownerPaired?"Paste new development key":"Enter owner pairing token"));
                addRenderableWidget(credential);
                action(left+8,132,Math.min(141,fieldW),20,ownerPaired?"Validate & save key":"Pair owner service",true,()->{
                    if(SafeDriftClient.development.busy)return;
                    String value=credential.getValue().strip();credential.setValue("");
                    if(ownerPaired)SafeDriftClient.development.submit(SafeDriftClient.username(minecraft),SafeDriftClient.config,value);
                    else SafeDriftClient.development.pair(SafeDriftClient.username(minecraft),SafeDriftClient.config,value);
                });
                if(ownerPaired){
                    action(left+8,158,Math.min(124,fieldW),20,"Check status",false,()->{
                        SafeDriftClient.development.check(SafeDriftClient.username(minecraft),SafeDriftClient.config);
                        if(SafeDriftClient.hypixel(minecraft)&&SafeDriftClient.config.syncAllowed())SafeDriftClient.tracker.requestRefresh(SafeDriftClient.username(minecraft),SafeDriftClient.config);
                    });
                    if(fieldW>=190)action(left+138,158,52,20,"Unpair",false,()->SafeDriftClient.development.unpair(SafeDriftClient.username(minecraft)));
                }
            }
        }else if(tab==Tab.SETTINGS){
            int fieldWidth=Math.min(420,right-left);
            action(left+8,94,Math.min(146,fieldWidth-16),20,SafeDriftClient.config.automaticSync?"Pause automatic sync":"Resume automatic sync",false,()->{
                Config c=SafeDriftClient.config;
                c.automaticSync=!c.automaticSync;
                SafeDriftClient.tracker.clear();
                if(c.syncAllowed()&&SafeDriftClient.hypixel(minecraft))
                    SafeDriftClient.tracker.tick(SafeDriftClient.username(minecraft),c,false);
                notice=c.save()?(c.automaticSync?"Automatic sync enabled":"Automatic sync paused"):"Preference changed for this session";
                rebuild();
            });
            action(left,141,Math.min(135,fieldWidth),20,"Toggle profile HUD",SafeDriftClient.config.hud,()->{SafeDriftClient.config.hud=!SafeDriftClient.config.hud;notice=SafeDriftClient.config.save()?"HUD "+(SafeDriftClient.config.hud?"enabled":"disabled"):"HUD changed; config write failed.";rebuild();});
            action(left,164,Math.min(78,fieldWidth),20,"HUD left",false,()->moveHud(-12,0));
            if(fieldWidth>=170)action(left+82,164,78,20,"HUD right",false,()->moveHud(12,0));
            action(left,187,Math.min(78,fieldWidth),20,"HUD up",false,()->moveHud(0,-12));
            if(fieldWidth>=170)action(left+82,187,78,20,"HUD down",false,()->moveHud(0,12));
        }else{
            if(SafeDriftClient.config.syncAllowed())action(Math.max(left,right-61),36,61,18,"Refresh",false,()->{
                if(!SafeDriftClient.hypixel(minecraft)){notice="Join Hypixel to refresh your profile.";return;}
                boolean requested=SafeDriftClient.tracker.requestRefresh(SafeDriftClient.username(minecraft),SafeDriftClient.config);
                notice=requested?"Refreshing selected profile…":"Please wait before refreshing again.";
            });
            if(trackerTab()){
                int fw=right-left;
                search=new EditBox(font,left,89,Math.max(45,fw-128),19,Component.literal("Filter upgrades"));
                search.setMaxLength(80);search.setValue(query);search.setResponder(s->{query=s;scroll=0;detail=null;});addRenderableWidget(search);
                action(right-123,89,61,19,all?"Show missing":"Show all",false,()->{all=!all;scroll=0;detail=null;rebuild();});
                action(right-58,89,58,19,sort?"Name sort":"Plan sort",false,()->{sort=!sort;scroll=0;detail=null;rebuild();});
            }else if(tab==Tab.OVERVIEW && SafeDriftClient.tracker.data==null){
                int cardW=(right-left-12)/3;
                int cardY=88;
                tile(left,cardY,cardW,44,Tab.ACCESSORIES,"Magical Power");
                tile(left+cardW+6,cardY,cardW,44,Tab.ATTRIBUTES,"Shard upgrades");
                tile(left+(cardW+6)*2,cardY,right-left-(cardW+6)*2,44,Tab.PETS,"Pet collection");
            }
        }
    }
    @Override public void tick(){
        super.tick();
        if(tab==Tab.DEVELOPMENT&&(!OwnerDevelopmentClient.owner(SafeDriftClient.username(minecraft))||ownerPaired!=SafeDriftClient.development.paired()))rebuild();
        if(tab==Tab.OVERVIEW&&overviewHasData!=(SafeDriftClient.tracker.data!=null))rebuild();
    }
    private void tile(int bx,int by,int bw,int bh,Tab target,String subtitle){
        addRenderableWidget(new WorkspaceButton(font,bx,by,bw,bh,target.label,false,()->switchTo(target),subtitle,()->SafeDriftClient.observed.icon("",target.name().toLowerCase(Locale.ROOT))));
    }
    private String profileStatus(){
        Config c=SafeDriftClient.config;
        if(!c.automaticSync)return "Automatic sync paused";
        if(!c.serviceAvailable())return "Live tracking pending a configured update";
        if(!SafeDriftClient.hypixel(minecraft))return "Join Hypixel to sync";
        return SafeDriftClient.tracker.status;
    }
    private void moveHud(int dx,int dy){Config c=SafeDriftClient.config;c.hudX=Math.max(0,Math.min(width-150,c.hudX+dx));c.hudY=Math.max(0,Math.min(height-31,c.hudY+dy));notice=c.save()?"HUD position saved.":"HUD position changed; config write failed.";}
    private void action(int bx,int by,int bw,int bh,String label,boolean selected,Runnable run){addRenderableWidget(new WorkspaceButton(font,bx,by,bw,bh,label,selected,run));}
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
    @Override public void extractRenderState(GuiGraphicsExtractor g,int rawX,int rawY,float delta){
        g.fill(0,0,width,height,0xb0101319);
        g.pose().pushMatrix();
        try {
        g.pose().translate(layout.x(),layout.y()).scale(layout.scale(),layout.scale());
        int mx=(int)Math.floor(layout.localX(rawX)),my=(int)Math.floor(layout.localY(rawY));
        g.fill(2,3,viewWidth+3,viewHeight+4,0x90101419);
        g.fill(0,0,viewWidth,viewHeight,BG);g.fill(0,0,side,viewHeight,SIDE);g.fill(side,0,side+1,viewHeight,BORDER);
        g.fill(0,0,viewWidth,32,SIDE);g.fill(0,31,viewWidth,32,BORDER);
        g.outline(0,0,viewWidth,viewHeight,BORDER);
        g.fill(8,8,11,22,ACCENT);txt(g,"SafeDrift QoL",16,8,ACCENT,side-20);
        txt(g,"SKYBLOCK WORKSPACE",16,19,MUTED,Math.max(0,side-20));
        txt(g,tab.label,left,11,TEXT,right-left-35);
        var tr=SafeDriftClient.tracker;var d=tr.data;
        txt(g,"v0.1.11",8,viewHeight-15,MUTED,side-12);
        if(tab==Tab.DEVELOPMENT){
            int cardW=Math.min(420,right-left);
            panel(g,left,39,cardW,Math.min(173,viewHeight-56));
            txt(g,"Owner development",left+8,48,ACCENT,cardW-16);
            txt(g,"Minecraft account: "+SafeDriftClient.username(minecraft),left+8,61,TEXT,cardW-16);
            boolean service=SafeDriftClient.config.serviceAvailable();
            txt(g,service?SafeDriftClient.development.status():"Owner service pending deployment",left+8,74,SafeDriftClient.development.needsKey()?YELLOW:MUTED,cardW-16);
            if(service){
                txt(g,ownerPaired?"Development key (stored on owner server)":"Owner pairing (one time)",left+8,91,TEXT,cardW-16);
                wrapped(g,SafeDriftClient.development.message,left+8,185,cardW-16,2,MUTED);
            }else{
                wrapped(g,"Your private key manager will be enabled when the authenticated owner service is deployed. No keys are stored in this review JAR.",left+8,91,cardW-16,4,MUTED);
            }
        }else if(tab==Tab.SETTINGS){
            panel(g,left,39,Math.min(420,right-left),82);
            int cardW=Math.min(420,right-left);
            txt(g,"Automatic profile detection",left+8,45,ACCENT,cardW-16);
            txt(g,"Minecraft account: "+SafeDriftClient.username(minecraft),left+8,57,TEXT,cardW-16);
            txt(g,"SkyBlock profile: "+(d==null?"Pending":d.profile()),left+8,69,TEXT,cardW-16);
            txt(g,profileStatus(),left+8,81,d!=null&&tr.status.equals("Synced")?GREEN:MUTED,cardW-16);
            txt(g,"Profile HUD · position "+SafeDriftClient.config.hudX+", "+SafeDriftClient.config.hudY,left,130,TEXT,right-left);
        }else{
            txt(g,SafeDriftClient.username(minecraft)+(d!=null?" / "+d.profile():" / Profile pending"),left,39,TEXT,right-left-66);
            String status=profileStatus();
            if(d!=null&&!status.equals("Synced"))status+=" · showing cached data";
            txt(g,status,left,54,tr.status.equals("Synced")?GREEN:YELLOW,right-left);
            if(d!=null){long age=Math.max(0,System.currentTimeMillis()/1000-d.refreshedAt());txt(g,"Selected profile · "+age/60+"m ago · "+d.mode(),left,66,MUTED,right-left);}
            else txt(g,"Automatic account and profile detection",left,66,MUTED,right-left);
            if(tab==Tab.OVERVIEW){
                if(d==null){
                    panel(g,left,140,right-left,Math.min(62,Math.max(1,viewHeight-157)));
                    txt(g,"Your selected SkyBlock profile",left+8,148,TEXT,right-left-16);
                    wrapped(g,SafeDriftClient.config.serviceAvailable()
                        ?"The Safehouse loads your profile automatically from your signed-in account."
                        :"A future service-ready update will sync automatically. No player setup needed.",left+8,160,right-left-16,2,MUTED);
                    if(SafeDriftClient.config.syncAllowed()&&SafeDriftClient.hypixel(minecraft)&&viewHeight>=222)
                        txt(g,"Inventory items observed: "+SafeDriftClient.observed.count(),left+8,185,MUTED,right-left-16);
                }else{
                    var s=d.sections().get("overview");int cols=right-left>=300?3:2;int w=(right-left-4*(cols-1))/cols;
                    int j=0;g.enableScissor(left,83,right,viewHeight-18);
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
        if(!notice.isBlank())txt(g,notice,left,viewHeight-12,ACCENT,right-left);
        super.extractRenderState(g,mx,my,delta);
        } finally {g.pose().popMatrix();}
    }
    private void renderTable(GuiGraphicsExtractor g,int mx,int my,TrackerData.Section s){
        if(s==null){visible=List.of();tableY=Integer.MAX_VALUE;txt(g,"Waiting for profile data",left,119,MUTED,right-left);return;}
        txt(g,s.note(),left,112,YELLOW,right-left);
        if(detail!=null){
            panel(g,left,124,right-left,Math.max(1,viewHeight-140));txt(g,"‹ Back  /  "+detail.name(),left+5,129,ACCENT,right-left-80);
            if(MarketAction.command(detail.auctionId(),detail.bazaarSearch())!=null&&!detail.complete()){g.fill(right-70,125,right-3,140,SELECTED);g.outline(right-70,125,67,15,ACCENT);txt(g,"Open item",right-66,129,ACCENT,62);}
            txt(g,detail.action()+" · "+detail.progress()+" · "+TrackerData.coins(detail.cost()),left+5,142,TEXT,right-left-10);
            g.enableScissor(left+4,154,right-4,Math.max(155,viewHeight-18));
            int yy=156-scroll;for(String d:detail.details()){wrapped(g,d,left+5,yy,right-left-10,2,MUTED);yy+=23;}
            if(detail.details().isEmpty())txt(g,"No additional route details.",left+5,yy,MUTED,right-left-10);
            g.disableScissor();return;
        }
        var stream=s.rows().stream().filter(r->(all||!r.complete())&&(r.name()+" "+r.action()+" "+r.rarity()).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)));
        if(sort)stream=stream.sorted(Comparator.comparing(TrackerData.Row::name,String.CASE_INSENSITIVE_ORDER));
        visible=stream.toList();
        int costX=right-59;tableY=139;g.fill(left,123,right,138,SIDE);
        txt(g,"Upgrade / action",left+5,127,MUTED,costX-left-7);txt(g,"Coins",costX,127,MUTED,right-costX-2);
        int maxScroll=Math.max(0,visible.size()*27-Math.max(0,viewHeight-18-tableY));scroll=Math.max(0,Math.min(scroll,maxScroll));
        if(viewHeight-18<=tableY)return;
        g.enableScissor(left,tableY,right,viewHeight-18);
        for(int i=0;i<visible.size();i++){
            int yy=tableY+i*27-scroll;if(yy+26<tableY||yy>=viewHeight-18)continue;var r=visible.get(i);
            boolean hover=mx>=left&&mx<right&&my>=Math.max(yy,tableY)&&my<yy+26;
            g.fill(left,yy,right,yy+26,hover?SELECTED:(i%2==0?SURFACE:SIDE));
            g.fill(left,yy+4,left+2,yy+22,Theme.rarity(r.rarity()));
            g.item(SafeDriftClient.observed.icon(r,sectionKey()),left+4,yy+5);
            txt(g,r.name(),left+23,yy+4,Theme.rarity(r.rarity()),costX-left-27);
            txt(g,r.action()+(r.progress().isBlank()?"":" · "+r.progress()),left+23,yy+15,MUTED,costX-left-27);
            txt(g,TrackerData.coins(r.cost()),costX,yy+4,r.cost()==null?MUTED:YELLOW,right-costX-3);
            String sub=r.efficiency()!=null?TrackerData.coins(r.efficiency())+"/MP":r.cumulative()!=null?"Σ "+TrackerData.coins(r.cumulative()):"";
            txt(g,sub,costX,yy+15,MUTED,right-costX-3);
        }
        if(visible.isEmpty())txt(g,"No matching upgrades.",left+5,tableY+8,MUTED,right-left-10);
        g.disableScissor();
    }
    private MouseButtonEvent workspaceEvent(MouseButtonEvent event){
        return new MouseButtonEvent(layout.localX(event.x()),layout.localY(event.y()),event.buttonInfo());
    }
    @Override public boolean mouseClicked(MouseButtonEvent rawEvent,boolean doubleClick){
        MouseButtonEvent event=workspaceEvent(rawEvent);
        if(super.mouseClicked(event,doubleClick))return true;
        if(event.button()!=com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT||!trackerTab()||event.x()<left||event.x()>=right)return false;
        if(detail!=null&&event.y()>=124&&event.y()<142){
            if(event.x()>=right-70&&!detail.complete()){String command=MarketAction.command(detail.auctionId(),detail.bazaarSearch());
                if(command!=null&&SafeDriftClient.hypixel(minecraft)&&minecraft.getConnection()!=null){minecraft.gui.setScreen(null);minecraft.getConnection().sendCommand(command);return true;}}
            detail=null;scroll=0;return true;}
        if(detail==null&&event.y()>=tableY&&event.y()<viewHeight-18){
            int i=(int)(event.y()-tableY+scroll)/27;
            if(i>=0&&i<visible.size()){detail=visible.get(i);scroll=0;return true;}
        }return false;
    }
    @Override public void mouseMoved(double mx,double my){super.mouseMoved(layout.localX(mx),layout.localY(my));}
    @Override public boolean mouseReleased(MouseButtonEvent event){return super.mouseReleased(workspaceEvent(event));}
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy){return super.mouseDragged(workspaceEvent(event),dx/layout.scale(),dy/layout.scale());}
    @Override public boolean mouseScrolled(double rawX,double rawY,double horizontal,double vertical){
        double mx=layout.localX(rawX),my=layout.localY(rawY);
        if(mx<left||mx>=right||my<32||my>=viewHeight||tab==Tab.SETTINGS||tab==Tab.DEVELOPMENT)return super.mouseScrolled(mx,my,horizontal,vertical);
        scroll=Math.max(0,scroll-(int)(vertical*27));if(detail!=null)scroll=Math.min(scroll,Math.max(0,detail.details().size()*23-(viewHeight-174)));
        if(tab==Tab.OVERVIEW&&SafeDriftClient.tracker.data!=null){int cols=right-left>=300?3:2;int count=SafeDriftClient.tracker.data.sections().get("overview").metrics().size();scroll=Math.min(scroll,Math.max(0,83+((count+cols-1)/cols)*34+45-viewHeight));}
        return true;
    }
    @Override public void onClose(){if(credential!=null)credential.setValue("");minecraft.gui.setScreen(null);}
}
