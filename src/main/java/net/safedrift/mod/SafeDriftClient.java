package net.safedrift.mod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.Locale;

public final class SafeDriftClient implements ClientModInitializer{
    static Config config;
    static final TrackerClient tracker=new TrackerClient();
    static final OwnerDevelopmentClient development=new OwnerDevelopmentClient();
    private static final PurchaseObservation purchaseObservation=new PurchaseObservation();
    static KeyMapping cursorKey;
    private static String lastStatus="";
    private static boolean hasSynced=false;
    private static boolean keyAlerted=false;
    private static int ownerRevision=0;
    static boolean wasHypixel=false;
    private static String lastAccount="";
    private static boolean openRequested=false;
    static final ObservedItems observed=new ObservedItems();
    static int localTicks=0;
    static String username(Minecraft mc){return mc.getUser().getName();}
    static boolean hypixel(Minecraft mc){
        var s=mc.getCurrentServer();
        if(mc.player==null||s==null||s.ip==null)return false;
        String host=s.ip.toLowerCase(Locale.ROOT).split(":",2)[0].replaceAll("\\.$","");
        return host.equals("hypixel.net")||host.endsWith(".hypixel.net");
    }
    @Override public void onInitializeClient(){
        config=Config.load();
        PurchaseOverlay.install();
        cursorKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.safedrift.shopping_cursor",InputConstants.KEY_K,KeyMapping.Category.register(Identifier.fromNamespaceAndPath("safedrift","controls"))),KeyMappingContext.IN_GAME);
        // SYSTEM/GAME messages only, not player chat or actionbar. Read-only observation.
        ClientReceiveMessageEvents.GAME.register((message,overlay)->{if(!overlay)purchaseObservation.receive(Minecraft.getInstance(),message.getString());});
        // Fabric intercepts this client command locally; no command packet goes to Hypixel.
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal("safedriftqol")
                .executes(context -> {
                    // Defer until the chat screen has finished closing.
                    openRequested=true;
                    return 1;
                })));

        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            boolean active=hypixel(mc);
            String account=username(mc);
            boolean changed=!account.equals(lastAccount);
            if(changed){development.account(account);keyAlerted=false;SafeDriftNotifications.reset();hasSynced=false;lastStatus="";}
            boolean ownerChanged=development.revision!=ownerRevision;
            ownerRevision=development.revision;
            if(changed||(wasHypixel&&!active)||ownerChanged){tracker.clear();observed.clear();purchaseObservation.clear();}
            lastAccount=account;
            if(active&&(!wasHypixel||changed)){
                development.check(account,config);keyAlerted=false;
            }
            if(active&&config.syncAllowed())tracker.tick(account,config,false);
            boolean newScope=!PurchaseOverlay.list().bound(active?tracker.data:null);
            PurchaseOverlay.bind(active?tracker.data:null);
            if(newScope)purchaseObservation.clear();
            if(active){PurchaseOverlay.tick();if(localTicks%2==0)purchaseObservation.tick(mc);}
            while(cursorKey.consumeClick()){if(active)PurchaseOverlay.openCursor();}
            if(active&&!tracker.loading&&!tracker.status.equals(lastStatus)){
                String st=tracker.status;
                if(st.equals("Synced")&&!hasSynced){SafeDriftNotifications.post(NotificationCenter.Kind.INFO,"Profile synced",tracker.data==null?"SkyBlock data ready.":tracker.data.profile()+" · tracker ready.",null,"");hasSynced=true;}
                else if(!st.equals("Synced")&&hasSynced&&(st.toLowerCase(Locale.ROOT).contains("error")||st.toLowerCase(Locale.ROOT).contains("unavailable"))){
                    SafeDriftNotifications.post(NotificationCenter.Kind.ERROR,"Profile sync interrupted","Check the service or refresh in SafeDrift.",null,"");hasSynced=false;
                }
                lastStatus=st;
            }
            if(active&&OwnerDevelopmentClient.owner(account)&&development.needsKey()){
                if(!keyAlerted){
                    keyAlerted=true;
                    SafeDriftNotifications.post(NotificationCenter.Kind.WARNING,"Development key required","Open SafeDrift → Development to renew.",null,"");
                }
            } else keyAlerted=false;
            if(active && (++localTicks%40==0 || !wasHypixel || changed))observed.observe(mc);
            if(active && localTicks%5==0)observed.observeAttributeMenu(mc);
            wasHypixel=active;
            if(openRequested){
                openRequested=false;
                if(mc.player!=null&&mc.getConnection()!=null){
                    if(active&&config.syncAllowed())tracker.tick(account,config,false);
                    try { WorkspaceUi.open(); }
                    catch (RuntimeException | LinkageError e) {
                        org.slf4j.LoggerFactory.getLogger("SafeDrift").error("Workspace UI could not initialize; using recovery layout",e);
                        mc.gui.setScreen(new WorkspaceScreen());
                    }
                }
            }
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("safedrift","shopping"),(g,delta)->PurchaseOverlay.drawWorld(g));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("safedrift","profile"),(g,delta)->{
            Minecraft mc=Minecraft.getInstance();
            if(!config.hud||!hypixel(mc)||mc.gui.screen()!=null||tracker.data==null)return;
            var d=tracker.data;
            int x=Math.max(0,Math.min(config.hudX,g.guiWidth()-150)),y=Math.max(0,Math.min(config.hudY,g.guiHeight()-31));
            g.fill(x,y,x+150,y+31,0xdd17191d);g.fill(x,y,x+2,y+31,Theme.ACCENT);
            g.text(mc.font,"SafeDrift  /  "+d.profile(),x+7,y+5,Theme.ACCENT,false);
            String mp=d.sections().get("overview").metrics().stream().filter(m->m.label().equals("Magical Power")).map(TrackerData.Metric::value).findFirst().orElse("—");
            g.text(mc.font,"MP: "+mp+"  ·  "+(tracker.status.equals("Synced")?"Synced":"Cached"),x+7,y+17,Theme.TEXT,false);
        });
    }
}
