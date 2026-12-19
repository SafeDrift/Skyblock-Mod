package net.safedrift.mod

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.sbo.guilib.core.dsl.*
import net.sbo.guilib.fabric.GuiLib
import net.sbo.guilib.fabric.GuiLibHud
import kotlin.math.*
import java.util.Locale

/** Native, client-only HUD document. Only explicit button presses may navigate markets.
 * No slot click packets, macros, automatic retries, or purchase confirmation. */
internal object PurchaseOverlay {
    private val queue = ShoppingList()
    private var hud: GuiLibHud? = null
    private var renderedRevision = -1L
    private var renderedHover = ""
    private var offset = 0
    private var lastOpened = ""
    private var lastNavigation = 0L
    private var lastScreen: Screen? = null
    private var rect: Frame? = null
    private var captured: Screen? = null
    private var shownAt = 0L
    private var closingAt = 0L
    private var failed = false
    private data class Frame(val screen: Screen,val x: Float,val y: Float,val w: Float,val h: Float,val scale: Float,val revision:Long) {
        fun inside(mx:Double,my:Double)=mx>=x&&my>=y&&mx<x+w&&my<y+h
    }
    @JvmStatic fun bind(snapshot: TrackerData.Snapshot?) {
        val changed=!queue.bound(snapshot)
        queue.bind(snapshot)
        if(changed) { rect=null;lastOpened="";offset=0;closingAt=0;renderedRevision=-1 }
    }
    @JvmStatic fun list()=queue
    private fun current()=SafeDriftClient.tracker.data
    private fun eligible():Boolean {
        val mc=Minecraft.getInstance()
        return SafeDriftClient.hypixel(mc)&&mc.connection!=null&&queue.bound(current())&&current()?.player()?.equals(SafeDriftClient.username(mc),ignoreCase=true)==true
    }
    @JvmStatic fun navigate(e:ShoppingList.Entry?,exact:Boolean,closeWorkspace:Boolean):Boolean {
        if(!eligible()||e==null)return false
        val now=System.currentTimeMillis()
        if(now-lastNavigation<400)return false
        val cmd=ShoppingList.command(e,now/1000,exact)?:return false
        // A single normal command, directly in response to the user's click.
        // Never send another command on a timer, menu load, or failed result.
        lastNavigation=now;lastOpened=e.key()
        if(closeWorkspace)GuiLib.close()
        Minecraft.getInstance().connection?.sendCommand(cmd)
        renderedRevision=-1
        return true
    }
    @JvmStatic fun install() {
        ScreenEvents.AFTER_INIT.register { _,screen,_,_ ->
            // The reserved side margin is calculated only for the ordinary centered chest screen.
            // Other menu implementations and narrow viewports fall back to the workspace checklist.
            if(screen.javaClass!=ContainerScreen::class.java)return@register
            ScreenEvents.afterExtract(screen).register { s,g,mx,my,_ -> draw(s,g,mx,my) }
            ScreenMouseEvents.allowMouseClick(screen).register { s,event ->
                val f=rect
                if(f==null||f.screen!==s||!f.inside(event.x(),event.y()))return@register true
                captured=s
                if(queue.shown()&&event.button()==0&&f.revision==queue.revision()&&eligible()&&s is ContainerScreen&&s.getMenu().carried.isEmpty)handle(hit(f,event.x(),event.y()))
                false // Never forward a click in the visible panel to the underlying container.
            }
            ScreenMouseEvents.allowMouseRelease(screen).register { s,_ ->
                if(captured===s){captured=null;false}else true
            }
            ScreenMouseEvents.allowMouseDrag(screen).register { s,_,_,_ -> captured!==s }
            ScreenMouseEvents.allowMouseScroll(screen).register { s,mx,my,_,vertical ->
                val f=rect
                if(f!=null&&f.screen===s&&f.revision==queue.revision()&&f.inside(mx,my)&&eligible()){
                    if(queue.shown()&&queue.focus()==null){offset=(offset-if(vertical>0)1 else if(vertical<0)-1 else 0).coerceIn(0,(queue.entries().size-5).coerceAtLeast(0));renderedRevision=-1}
                    false
                }else true
            }
            ScreenEvents.remove(screen).register { s -> if(lastScreen===s){rect=null;captured=null;lastScreen=null;closingAt=0} }
        }
    }
    @JvmStatic fun drawWorld(g:GuiGraphicsExtractor){
        if(failed||!eligible()||!queue.shown()||Minecraft.getInstance().gui.screen()!=null)return
        try{
            val doc=hud?:GuiLibHud(listOf("safedrift:ui/purchase.css")).also{hud=it}
            rect=null
            if(lastScreen!=null||renderedRevision!=queue.revision()||renderedHover!="world"){
                lastScreen=null;renderedHover="world"
                doc.render{overlay("world")}
                renderedRevision=queue.revision()
            }
            val scale=minOf(0.9f,(g.guiHeight()-10f)/max(expectedHeight(),doc.height+4f),g.guiWidth()/400f)
            if(scale>=.5f)doc.draw(g,6f,max(5f,(g.guiHeight()-max(170f,doc.height)*scale)/2f),scale)
        }catch(e:RuntimeException){failed=true;rect=null;org.slf4j.LoggerFactory.getLogger("SafeDrift").warn("Purchase HUD disabled",e)}
    }
    private fun hit(f:Frame,mx:Double,my:Double):String {
        if(!f.inside(mx,my))return ""
        val x=(mx-f.x)/f.scale;val y=(my-f.y)/f.scale
        val selectors=mutableListOf("close","list","edit","edit2","next","clear","add","open","search","prev","more")
        for(i in 0..4){selectors.add("item$i");selectors.add("done$i");selectors.add("remove$i")}
        for(id in selectors){
            val b=hud?.bounds("#$id")?:continue
            if(x>=b.x&&y>=b.y&&x<b.x+b.width&&y<b.y+b.height)return id
        }
        return ""
    }
    private fun expectedHeight():Float=if(queue.focus()!=null)255f else 125f+min(5,queue.entries().size)*41f+(if(queue.entries().size>5)36f else 0f)
    private fun handle(id:String){
        when(id){
            "close" -> { closingAt=if(SafeDriftClient.config.motion)System.currentTimeMillis() else 0;queue.hide() }
            "list" -> queue.showQueue()
            "edit","edit2" -> WorkspaceUi.open()
            "add" -> queue.addFocus()
            "open" -> navigate(queue.focus(),true,false)
            "search" -> navigate(queue.focus(),false,false)
            "clear" -> queue.clearDone()
            "next" -> navigate(queue.entries().firstOrNull{!it.done()},false,false)
            "prev" -> offset=(offset-5).coerceAtLeast(0)
            "more" -> offset=(offset+5).coerceAtMost((queue.entries().size-5).coerceAtLeast(0))
            else -> {
                val i=id.lastOrNull()?.digitToIntOrNull()?:return
                val entry=queue.entries().getOrNull(offset+i)?:return
                when{
                    id.startsWith("item")->navigate(entry,false,false)
                    id.startsWith("done")->queue.toggle(entry.key())
                    id.startsWith("remove")->queue.remove(entry.key())
                }
            }
        }
        renderedRevision=-1
    }
    private fun draw(screen:Screen,g:GuiGraphicsExtractor,mx:Int,my:Int){
        val now=System.currentTimeMillis()
        val leaving=!queue.shown()&&closingAt>0&&screen===lastScreen&&now-closingAt in 0..175
        if(failed||!eligible()||(!queue.shown()&&!leaving)||screen !is ContainerScreen||!screen.getMenu().carried.isEmpty){rect=null;return}
        val width=screen.width.toFloat();val height=screen.height.toFloat()
        val rightMargin=(width-176f)/2f-12f
        val scale=minOf(1.15f,rightMargin/180f,(height-10f)/max(expectedHeight(),(hud?.height?:0f)+4f))
        if(scale<0.50f){rect=null;return}
        try {
            val doc=hud?:GuiLibHud(listOf("safedrift:ui/purchase.css")).also{hud=it}
            if(lastScreen!==screen){lastScreen=screen;shownAt=now;closingAt=0;renderedRevision=-1;rect=null}
            val hover=if(leaving)"" else rect?.let{hit(it,mx.toDouble(),my.toDouble())}?:""
            offset=offset.coerceIn(0,(queue.entries().size-5).coerceAtLeast(0))
            if(renderedRevision!=queue.revision()||renderedHover!=hover){
                doc.render { overlay(hover,leaving) }
                renderedRevision=queue.revision();renderedHover=hover
            }
            val w=178f*scale
            val h=max(170f,doc.height)*scale
            val elapsed=((now-shownAt)/250f).coerceIn(0f,1f)
            val slide=if(SafeDriftClient.config.motion&&!leaving) (1f-elapsed).pow(3)*3f else 0f
            val x=width-w-7f+slide
            val y=((height-h)/2f).coerceAtLeast(4f)
            doc.draw(g,x,y,scale)
            if(x+doc.width*scale>width||y+doc.height*scale>height){rect=null;return}
            rect=Frame(screen,x,y,doc.width*scale,doc.height*scale,scale,queue.revision())
        }catch(e:RuntimeException){
            failed=true;rect=null
            org.slf4j.LoggerFactory.getLogger("SafeDrift").warn("Purchase overlay disabled for this session",e)
        }
    }
    private fun NodeBuilder.overlay(hover:String,leaving:Boolean=false){
        val focus=queue.focus()
        div(className=(if(SafeDriftClient.config.motion)"purchase-panel motion" else "purchase-panel")+(if(leaving)" leaving" else "")) {
            div(className="purchase-header"){
                img("safedrift:logo-hd.png",className="purchase-logo")
                div(className="purchase-grow"){
                    div(className="purchase-title"){+(if(focus!=null)"Purchase guide" else "Shopping checklist")}
                    div(className="purchase-eyebrow"){+"SAFEDRIFT · MARKET"}
                }
                if(focus!=null)control("list","☷",hover,"plain")
                else control("edit","+",hover,"plain")
                control("close","×",hover,"plain")
            }
            div(className="purchase-content",key=if(focus!=null)"guide:"+focus.key() else "queue"){
                if(focus!=null){
                    val p=focus.purchase()
                    div(className="purchase-hero"){
                        div(className="purchase-art large",style=rarityBorder(p.rarity())){
                            item(SafeDriftClient.observed.icon(p.asRow(),focus.section()),className="purchase-skin large",decorations=false)
                        }
                        div(className="purchase-grow"){
                            div(className="purchase-eyebrow",style=rarityColor(p.rarity())){+p.rarity().replace('_',' ')}
                            div(className="purchase-item-name",style=rarityColor(p.rarity())){+p.name()}
                            div(className="purchase-muted"){+focus.target().takeIf{it!=p.name()}.orEmpty()}
                        }
                    }
                    div(className="purchase-metrics"){
                        div(className="purchase-metric"){div(className="purchase-muted"){+"Quantity"};div(className="purchase-big"){+("×"+p.quantity())}}
                        div(className="purchase-metric"){div(className="purchase-muted"){+"Estimate"};div(className="purchase-coin"){+TrackerData.coins(p.cost())}}
                    }
                    div(className="purchase-route"){+((if(p.market()=="bazaar")"Bazaar · /bz " else "Auction House · /ahs ")+p.name())}
                    div(className="purchase-actions"){
                        control("add","+ Checklist",hover)
                        control("open",if(p.market()=="auction"&&MarketAction.validAuction(p.auctionId())&&ShoppingList.fresh(focus.quoteTime(),System.currentTimeMillis()/1000))"Open listing" else "Open market",hover,"primary")
                    }
                    if(p.market()=="auction"&&MarketAction.validAuction(p.auctionId()))control("search","Search all listings",hover)
                    div(className="purchase-muted"){+if(!ShoppingList.fresh(focus.quoteTime(),System.currentTimeMillis()/1000))"Old estimate: refresh before purchasing." else "Confirm rarity, quantity and price yourself."}
                }else{
                    val rows=queue.entries();val done=rows.count{it.done()};val left=rows.size-done
                    div(className="purchase-progress"){
                        div{div(className="purchase-title"){+"$done / ${rows.size}"};div(className="purchase-muted"){+"Completed"}}
                        div(className="purchase-track"){div(className="purchase-fill",style="width: ${if(rows.isEmpty())0 else done*100/rows.size}%;"){}}
                        span(className="purchase-eyebrow"){+"$left left"}
                    }
                    if(rows.isEmpty())div(className="purchase-muted"){+"Add upgrades from the workspace."}
                    for((i,e) in rows.drop(offset).take(5).withIndex()){
                        val p=e.purchase()
                        div(className="purchase-row"+(if(e.done())" done" else if(e.key()==lastOpened)" active" else "")+(if(hover=="item$i")" hot" else ""),key=e.key()){
                            button(id="item$i",className="purchase-row-item"){
                                div(className="purchase-art",style=rarityBorder(p.rarity())){item(SafeDriftClient.observed.icon(p.asRow(),e.section()),className="purchase-skin",decorations=false)}
                                div(className="purchase-grow"){
                                    div(className="purchase-row-name",style=rarityColor(p.rarity())){+p.name()}
                                    div(className="purchase-row-sub"){span(className="purchase-muted"){+("×${p.quantity()} · "+if(p.market()=="bazaar")"BZ" else "AH")};span(className="purchase-coin small"){+TrackerData.coins(p.cost())}}
                                }
                            }
                            control("done$i",if(e.done())"✓" else "○",hover,if(e.done())"plain checked" else "plain")
                            control("remove$i","×",hover,"plain")
                        }
                    }
                    if(rows.size>5)div(className="purchase-actions"){
                        control("prev","‹",hover);span(className="purchase-muted"){+"${offset+1}–${min(offset+5,rows.size)} / ${rows.size}"};control("more","›",hover)
                    }
                    val remaining=rows.filter{!it.done()}
                    val known=remaining.mapNotNull{it.purchase().cost()}.sum()
                    div(className="purchase-summary"){
                        div(className="purchase-grow"){div(className="purchase-muted"){+if(remaining.any{it.purchase().cost()==null})"Known subtotal" else if(remaining.any{!ShoppingList.fresh(it.quoteTime(),System.currentTimeMillis()/1000)})"Cached estimate" else "Remaining estimate"};div(className="purchase-coin"){+TrackerData.coins(known)}}
                        control("clear","Clear done",hover,"plain")
                    }
                    div(className="purchase-actions"){control("edit2","+ Add items",hover);control("next","Open next ›",hover,"primary")}
                    div(className="purchase-muted"){+if(hover=="world")"Open a menu or /safedriftqol to interact." else "Click to navigate. Check off after buying."}
                }
            }
        }
    }
    private fun NodeBuilder.control(id:String,label:String,hover:String,kind:String="secondary"){
        button(id=id,className="purchase-btn $kind"+(if(hover==id)" hot" else "")){+label}
    }
    private fun rarityColor(s:String)="color: #%06x;".format(Theme.rarity(s) and 0xffffff)
    private fun rarityBorder(s:String)="border-color: #%06x;".format(Theme.rarity(s) and 0xffffff)
}
