package net.safedrift.mod

import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.sbo.guilib.core.dsl.*
import net.sbo.guilib.fabric.GuiLibHud
import kotlin.math.*

/** Native draggable shopping window. Input is consumed only within the rendered overlay.
 * Never clicks a server slot, buys, bids or confirms a transaction. */
internal object PurchaseOverlay {
    private const val WIDTH=202f
    private const val ROWS=5
    private val queue=ShoppingList()
    private var hud:GuiLibHud?=null
    private var renderedSignature=""
    private var offset=0
    private var lastOpened=""
    private var lastNavigation=0L
    private var frame:Frame?=null
    private var capture:Capture?=null
    private var cycle=0
    private var wasVisible=false
    private var closingAt=0L
    private var failed=false
    private var cached:Ui?=null
    private var measuredHeight=0f
    private var measuredLayout=""
    data class Action(val id:String,val product:String="")
    private data class Frame(val screen:Screen?,val rect:OverlayGeometry.Rect,val buttons:Map<Action,OverlayGeometry.Rect>,val header:OverlayGeometry.Rect?,val scale:Float){
        fun hit(x:Double,y:Double):Action?=if(!rect.contains(x,y))null else buttons.entries.firstOrNull{it.value.contains(x,y)}?.key
            ?:if(header?.contains(x,y)==true)Action("drag") else Action("panel")
    }
    private data class Capture(val screen:Screen,val button:Int,val action:Action,val dx:Double,val dy:Double)
    private data class Ui(val products:List<ShoppingList.Product>,val focus:ShoppingList.Entry?,val completed:Int,val minimized:Boolean,val offset:Int,val motion:Boolean)
    @JvmStatic fun bind(snapshot:TrackerData.Snapshot?){
        val changed=!queue.bound(snapshot);queue.bind(snapshot)
        if(changed){frame=null;capture=null;lastOpened="";offset=0;closingAt=0;renderedSignature="";wasVisible=false;cached=null;measuredHeight=0f}
    }
    @JvmStatic fun list()=queue
    @JvmStatic fun eligible():Boolean{
        val mc=Minecraft.getInstance()
        val data=SafeDriftClient.tracker.data
        return SafeDriftClient.hypixel(mc)&&mc.connection!=null&&queue.bound(data)&&data?.player()?.equals(SafeDriftClient.username(mc),ignoreCase=true)==true
    }
    @JvmStatic fun lastProduct():String?=lastOpened.takeIf{System.currentTimeMillis()-lastNavigation<120000&&it.isNotBlank()}
    private fun carrying(screen:Screen?)=screen is AbstractContainerScreen<*>&&!screen.getMenu().carried.isEmpty
    @JvmStatic fun navigate(e:ShoppingList.Entry?,exact:Boolean,closeWorkspace:Boolean):Boolean {
        val mc=Minecraft.getInstance()
        if(!eligible()||e==null||carrying(mc.gui.screen()))return false
        val now=System.currentTimeMillis()
        if(now-lastNavigation<350)return false
        val cmd=ShoppingList.command(e,now/1000,exact)?:return false
        // The exact same user-initiated command path is used in workspace and overlay.
        // Close the player's current menu normally before opening another market; no simulated clicks.
        val screen=mc.gui.screen()
        if(screen!=null)screen.onClose()
        lastNavigation=now;lastOpened=ShoppingList.productKey(e)
        mc.connection?.sendCommand(cmd)
        renderedSignature=""
        return true
    }
    @JvmStatic fun observed(key:String,amount:Int){finish(queue.completeProduct(key,amount,System.currentTimeMillis()),true)}
    @JvmStatic fun complete(key:String){finish(queue.completeManual(key,System.currentTimeMillis()),false)}
    private fun finish(result:ShoppingList.Completion?,automatic:Boolean){
        if(result==null)return
        val p=result.product();val item=p.purchase()
        if(result.finished()){
            SafeDriftNotifications.post(NotificationCenter.Kind.SUCCESS,if(automatic)"Purchase completed" else "Marked complete",
                "${item.name()} · ${result.amount()} received",item,p.first().section())
            if(result.allFinished())SafeDriftNotifications.post(NotificationCenter.Kind.SUCCESS,"Shopping complete","All checklist items completed.",null,"")
        }else if(automatic)SafeDriftNotifications.post(NotificationCenter.Kind.INFO,"Purchase recorded","${item.name()} · ${p.left()} still needed",item,p.first().section())
        renderedSignature=""
    }
    @JvmStatic fun tick(){
        queue.prune(System.currentTimeMillis())
        val mc=Minecraft.getInstance()
        if(mc.gui.screen() is ShoppingCursorScreen&&!queue.shown())mc.gui.screen()?.onClose()
    }
    @JvmStatic fun openCursor(){
        val mc=Minecraft.getInstance()
        if(!eligible()||mc.gui.screen()!=null)return
        if(!queue.shown()&&queue.remaining()>0)queue.showQueue()
        if(queue.shown())mc.gui.setScreen(ShoppingCursorScreen())
    }
    private fun skip(screen:Screen):Boolean=screen is WorkspaceScreen||screen.title.string=="SafeDrift"
    @JvmStatic fun install(){
        ScreenEvents.AFTER_INIT.register { _,s,_,_ ->
            ScreenEvents.afterExtract(s).register { screen,g,mx,my,_ ->
                if(!skip(screen))draw(screen,g,mx.toDouble(),my.toDouble()) else frame=null
                SafeDriftNotifications.draw(g)
            }
            ScreenMouseEvents.allowMouseClick(s).register { screen,event ->
                val f=frame
                if(f==null||f.screen!==screen||!eligible()||!f.rect.contains(event.x(),event.y()))return@register true
                // MC 26.3 uses SDL button identifiers: LEFT is 1, not the old GLFW 0.
                val a=f.hit(event.x(),event.y())?:Action("panel")
                capture=Capture(screen,event.button(),if(event.button()==InputConstants.MOUSE_BUTTON_LEFT&&!carrying(screen)&&queue.shown())a else Action("panel"),
                    event.x()-f.rect.x(),event.y()-f.rect.y())
                renderedSignature=""
                false
            }
            ScreenMouseEvents.allowMouseDrag(s).register { screen,event,_,_ ->
                val c=capture?:return@register true
                if(c.screen!==screen||c.button!=event.button())return@register true
                if(c.action.id=="drag"){
                    val f=frame
                    if(f!=null&&f.screen===screen){
                        val cfg=SafeDriftClient.config
                        cfg.shoppingX=OverlayGeometry.anchor((event.x()-c.dx).toFloat(),screen.width.toFloat(),f.rect.w())
                        cfg.shoppingY=OverlayGeometry.anchor((event.y()-c.dy).toFloat(),screen.height.toFloat(),f.rect.h())
                    }
                }
                false
            }
            ScreenMouseEvents.allowMouseRelease(s).register { screen,event ->
                val c=capture?:return@register true
                if(c.button!=event.button())return@register true
                capture=null;renderedSignature=""
                if(c.screen===screen&&c.button==InputConstants.MOUSE_BUTTON_LEFT){
                    if(c.action.id=="drag")SafeDriftClient.config.save()
                    else if(queue.shown()&&eligible()&&!carrying(screen)&&frame?.takeIf{it.screen===screen}?.hit(event.x(),event.y())==c.action)handle(c.action)
                }
                false
            }
            ScreenMouseEvents.allowMouseScroll(s).register { screen,mx,my,_,dy ->
                val f=frame
                if(f==null||f.screen!==screen||!f.rect.contains(mx,my)||!eligible())return@register true
                if(queue.shown()&&queue.focus()==null&&!SafeDriftClient.config.shoppingMinimized){
                    offset=(offset-if(dy>0)1 else if(dy<0)-1 else 0).coerceIn(0,(queue.products().size-ROWS).coerceAtLeast(0));renderedSignature=""
                }
                false
            }
            ScreenEvents.remove(s).register { screen ->
                if(frame?.screen===screen)frame=null
                if(capture?.screen===screen){if(capture?.action?.id=="drag")SafeDriftClient.config.save();capture=null}
            }
        }
    }
    @JvmStatic fun drawWorld(g:GuiGraphicsExtractor){
        if(Minecraft.getInstance().gui.screen()!=null)return
        draw(null,g,-1.0,-1.0)
        SafeDriftNotifications.draw(g)
    }
    private fun handle(a:Action){
        when(a.id){
            "close"->queue.hide()
            "min"->{val c=SafeDriftClient.config;c.shoppingMinimized=!c.shoppingMinimized;c.save()}
            "edit"->WorkspaceUi.openChecklist()
            "list"->queue.showQueue()
            "add"->{queue.addFocus();queue.showQueue()}
            "next"->{val p=queue.products().firstOrNull{!it.done()};if(!navigate(p?.next(),true,false))unavailable()}
            "open"->{if(!navigate(queue.focus(),true,false))unavailable()}
            "search"->{if(!navigate(queue.focus(),false,false))unavailable()}
            "prev"->offset=(offset-ROWS).coerceAtLeast(0)
            "more"->offset=(offset+ROWS).coerceAtMost((queue.products().size-ROWS).coerceAtLeast(0))
            "purchase","item"->{if(!navigate(queue.product(a.product)?.next(),true,false))unavailable()}
            "done"->complete(a.product)
            "remove"->queue.removeProduct(a.product)
        }
        renderedSignature=""
    }
    private fun unavailable(){SafeDriftNotifications.post(NotificationCenter.Kind.WARNING,"Market unavailable","Refresh the profile or open the market manually.",null,"")}
    private fun actualRect(doc:GuiLibHud,id:String,x:Float,y:Float,scale:Float):OverlayGeometry.Rect?=doc.bounds("#$id")?.let{OverlayGeometry.map(OverlayGeometry.Rect(it.x,it.y,it.width,it.height),x,y,scale)}
    private fun draw(screen:Screen?,g:GuiGraphicsExtractor,mx:Double,my:Double){
        val now=System.currentTimeMillis()
        if(failed||!eligible()||Minecraft.getInstance().gui.overlay()!=null){frame=null;wasVisible=false;cached=null;return}
        val visible=queue.shown()&&(queue.focus()!=null||queue.products().isNotEmpty())
        if(visible&&!wasVisible){cycle++;closingAt=0;renderedSignature=""}
        if(!visible&&wasVisible){closingAt=now;renderedSignature=""}
        wasVisible=visible
        val leaving=!visible&&closingAt>0&&now-closingAt<200&&SafeDriftClient.config.motion&&cached!=null
        if(!visible&&!leaving){frame=null;cached=null;return}
        val c=SafeDriftClient.config
        try{
            val doc=hud?:GuiLibHud(listOf("safedrift:ui/purchase.css")).also{hud=it}
            val products=queue.products()
            offset=offset.coerceIn(0,(products.size-ROWS).coerceAtLeast(0))
            var ui=if(leaving)cached!! else Ui(products,queue.focus(),queue.completed(),c.shoppingMinimized,offset,c.motion)
            val sw=g.guiWidth().toFloat();val sh=g.guiHeight().toFloat()
            if(sw<60||sh<40){frame=null;return}
            val blocker=ContainerGeometry.bounds(screen)
            fun expected(v:Ui)=if(v.minimized)37f else if(v.focus!=null)249f else 127f+min(ROWS,v.products.size)*53f+(if(v.products.size>ROWS)24f else 0f)
            fun layoutKey(v:Ui)= "${v.minimized}:${v.focus!=null}:${min(ROWS,v.products.size)}:${v.products.size>ROWS}"
            fun choose(v:Ui):Pair<OverlayGeometry.Rect,Float>?{
                val h=max(expected(v),if(measuredLayout==layoutKey(v))measuredHeight+2 else 0f)
                var scale=OverlayGeometry.scale(sw,sh,WIDTH,h,c.shoppingScale())
                fun placed(s:Float)=OverlayGeometry.place(sw,sh,WIDTH*s,h*s,c.shoppingX(),c.shoppingY())
                var pos=OverlayGeometry.avoid(placed(scale),blocker,sw,sh)
                if(pos==null&&blocker!=null){
                    val side=max(blocker.x()-2*OverlayGeometry.MARGIN,sw-blocker.x()-blocker.w()-2*OverlayGeometry.MARGIN)
                    if(side>0){scale=min(scale,side/WIDTH);if(scale>=.36f)pos=OverlayGeometry.avoid(placed(scale),blocker,sw,sh)}
                }
                return pos?.let{it to scale}
            }
            var choice=choose(ui)
            if(choice==null){ui=ui.copy(minimized=true);choice=choose(ui)}
            if(choice==null){ // Tiny/custom menu: keep a small visible title; no actions over slots.
                frame=null;return
            }
            val (pos,scale)=choice
            val hover=if(leaving||carrying(screen))null else frame?.takeIf{it.screen===screen}?.hit(mx,my)
            val press=capture?.takeIf{it.screen===screen}?.action
            val signature="${queue.revision()}:${ui.minimized}:${ui.offset}:${ui.motion}:$hover:$press:$leaving:$cycle:$lastOpened"
            if(signature!=renderedSignature||measuredLayout!=layoutKey(ui)){
                doc.render{overlay(ui,hover,press,leaving)}
                renderedSignature=signature
            }
            doc.draw(g,pos.x(),pos.y(),scale)
            val panel=actualRect(doc,"shop-panel",pos.x(),pos.y(),scale)?:run{frame=null;return}
            measuredHeight=panel.h()/scale;measuredLayout=layoutKey(ui)
            if(!leaving)cached=ui
            // Read the *actual* panel and button bounds, not the wrapper (which may be full-width).
            val actions=linkedMapOf<Action,OverlayGeometry.Rect>()
            fun register(id:String,a:Action){actualRect(doc,id,pos.x(),pos.y(),scale)?.let{actions[a]=it}}
            for(id in listOf("close","min","edit","list","add","next","open","search","prev","more"))register(id,Action(id))
            if(!ui.minimized&&ui.focus==null)for((i,p) in ui.products.drop(ui.offset).take(ROWS).withIndex()){
                if(!p.done()){register("purchase$i",Action("purchase",p.key()));register("item$i",Action("item",p.key()));register("done$i",Action("done",p.key()))}
                register("remove$i",Action("remove",p.key()))
            }
            frame=Frame(screen,panel,actions,actualRect(doc,"shop-header",pos.x(),pos.y(),scale),scale)
        }catch(e:RuntimeException){failed=true;frame=null;org.slf4j.LoggerFactory.getLogger("SafeDrift").warn("Shopping overlay disabled for this session",e)}
    }
    private fun NodeBuilder.overlay(ui:Ui,hover:Action?,press:Action?,leaving:Boolean){
        val focus=ui.focus
        div(id="shop-panel",className="purchase-panel"+(if(ui.motion)" motion" else " reduced")+(if(leaving)" leaving" else ""),key=cycle){
            div(id="shop-header",className="purchase-header"){
                img("safedrift:logo-hd.png",className="purchase-logo")
                div(className="purchase-grow"){
                    div(className="purchase-title"){+if(focus!=null)"Purchase guide" else "Shopping checklist"}
                    div(className="purchase-eyebrow"){+if(ui.minimized)"${ui.products.count{!it.done()}} remaining" else "SAFEDRIFT · SHOPPING"}
                }
                control("min",if(ui.minimized)"+" else "−",Action("min"),hover,press,"plain")
                control("edit","☷",Action("edit"),hover,press,"plain")
                control("close","×",Action("close"),hover,press,"plain")
            }
            if(!ui.minimized)div(className="purchase-content",key=if(focus!=null)"guide:"+focus.key() else "queue"){
                if(focus!=null){
                    val p=focus.purchase()
                    div(className="purchase-hero"){
                        div(className="purchase-art large",style=rarityBorder(p.rarity())){item(SafeDriftClient.observed.icon(p.asRow(),focus.section()),className="purchase-skin large",decorations=false)}
                        div(className="purchase-grow"){div(className="purchase-eyebrow",style=rarityColor(p.rarity())){+p.rarity().replace('_',' ')};div(className="purchase-item-name",style=rarityColor(p.rarity())){+p.name()};div(className="purchase-muted"){+focus.target().takeIf{it!=p.name()}.orEmpty()}}
                    }
                    div(className="purchase-metrics"){
                        div(className="purchase-metric"){div(className="purchase-muted"){+"Quantity remaining"};div(className="purchase-big"){+"×${focus.left()}"}}
                        div(className="purchase-metric"){div(className="purchase-muted"){+"Estimate"};div(className="purchase-coin"){+TrackerData.coins(focus.remainingCost())}}
                    }
                    div(className="purchase-route"){+if(p.market()=="bazaar")"Bazaar" else "Auction House"}
                    div(className="purchase-actions"){control("list","☷ Checklist",Action("list"),hover,press);control("open","Purchase ↗",Action("open"),hover,press,"primary")}
                    if(p.market()=="auction")control("search","Search listings",Action("search"),hover,press)
                    div(className="purchase-muted"){+if(focus.done())"Purchase completed" else "Verify item, rarity, quantity and price."}
                }else{
                    val rows=ui.products;val left=rows.count{!it.done()};val total=left+ui.completed
                    div(className="purchase-progress"){
                        div{div(className="purchase-title"){+"${ui.completed} / $total"};div(className="purchase-muted"){+"Completed"}}
                        div(className="purchase-track"){div(className="purchase-fill",style="width: ${if(total==0)0 else ui.completed*100/total}%;"){}}
                        span(className="purchase-eyebrow"){+"$left left"}
                    }
                    for((i,product) in rows.drop(ui.offset).take(ROWS).withIndex()){
                        val p=product.purchase()
                        val done=product.done()
                        val active=product.key()==lastOpened
                        div(className="purchase-row"+(if(done)" done" else if(active)" active" else ""),key=product.key()){
                            div(className="purchase-row-top"){
                                button(id="item$i",className="purchase-row-item"+(if(hover==Action("item",product.key()))" hot" else "")){
                                    div(className="purchase-art",style=rarityBorder(p.rarity())){item(SafeDriftClient.observed.icon(p.asRow(),product.first().section()),className="purchase-skin",decorations=false)}
                                    div(className="purchase-grow"){
                                        div(className="purchase-row-name",style=rarityColor(p.rarity())){+p.name()}
                                        div(className="purchase-row-sub"){span(className="purchase-muted"){+("×${product.left()} · "+if(p.market()=="bazaar")"BZ" else "AH")};span(className="purchase-coin small"){+if(product.partialPrice())(if(product.knownCost()>0)TrackerData.coins(product.knownCost())+"+" else "—") else TrackerData.coins(product.total())}}
                                    }
                                }
                                control("remove$i","×",Action("remove",product.key()),hover,press,"plain")
                            }
                            div(className="purchase-actions"){
                                if(done)div(className="purchase-completed"){+"✓ Completed"} else {
                                    control("purchase$i","Purchase ↗",Action("purchase",product.key()),hover,press,"primary")
                                    control("done$i","□ Done",Action("done",product.key()),hover,press,"secondary")
                                }
                            }
                        }
                    }
                    if(rows.size>ROWS)div(className="purchase-actions"){control("prev","‹",Action("prev"),hover,press);span(className="purchase-grow purchase-muted"){+"${ui.offset+1}–${min(ui.offset+ROWS,rows.size)} / ${rows.size}"};control("more","›",Action("more"),hover,press)}
                    val pending=rows.filter{!it.done()}
                    div(className="purchase-summary"){
                        div(className="purchase-grow"){div(className="purchase-muted"){+if(pending.any{it.partialPrice()})"Known subtotal" else if(pending.any{!ShoppingList.fresh(it.stamp(),System.currentTimeMillis()/1000)})"Cached estimate" else "Remaining estimate"};div(className="purchase-coin"){+TrackerData.coins(pending.sumOf{it.knownCost()})}}
                        control("next","Next ↗",Action("next"),hover,press,"primary")
                    }
                    div(className="purchase-muted"){+"Drag title bar · Open chat or use cursor key"}
                }
            }
        }
    }
    private fun NodeBuilder.control(id:String,label:String,action:Action,hover:Action?,press:Action?,kind:String="secondary"){
        button(id=id,className="purchase-btn $kind"+(if(hover==action)" hot" else "")+(if(press==action)" pressed" else "")){+label}
    }
    private fun rarityColor(s:String)="color: #%06x;".format(Theme.rarity(s) and 0xffffff)
    private fun rarityBorder(s:String)="border-color: #%06x;".format(Theme.rarity(s) and 0xffffff)
}
