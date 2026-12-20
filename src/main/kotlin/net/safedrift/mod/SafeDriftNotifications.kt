package net.safedrift.mod

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.sounds.SoundEvents
import net.sbo.guilib.core.dsl.*
import net.sbo.guilib.fabric.GuiLibHud
import kotlin.math.*

/** Shared local notification system for SafeDrift features. History never contains API keys or raw chat. */
internal object SafeDriftNotifications {
    private val center=NotificationCenter()
    private var hud:GuiLibHud?=null
    private var signature=""
    private var failed=false
    @JvmStatic fun post(kind:NotificationCenter.Kind,title:String,detail:String,item:TrackerData.Purchase?,section:String){
        val c=SafeDriftClient.config?:return
        center.post(kind,title.take(80),detail.take(180),item,section,System.currentTimeMillis(),c.notificationSeconds()*1000L,c.notifications)
        if(c.notifications&&c.notificationSound)try{
            Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK,1.2f))
        }catch(_:RuntimeException){}
        signature=""
    }
    @JvmStatic fun history()=center.history()
    @JvmStatic fun clearHistory(){center.clearHistory()}
    @JvmStatic fun reset(){center.reset();signature=""}
    @JvmStatic fun draw(g:GuiGraphicsExtractor){
        val c=SafeDriftClient.config?:return
        if(failed)return
        if(!c.notifications){center.clearActive();return}
        val now=System.currentTimeMillis()
        val rows=center.active(now)
        if(rows.isEmpty())return
        try{
            val doc=hud?:GuiLibHud(listOf("safedrift:ui/notifications.css")).also{hud=it}
            val stamp=rows.joinToString(";"){n->"${n.id()}:${(now-n.start())/50}:${c.motion}"}
            if(stamp!=signature){
                doc.render{
                    div(className="sd-notifications"+if(c.motion)" motion" else " reduced"){
                        for(n in rows){
                            val age=now-n.start()
                            val leaving=age>=n.duration()
                            div(className="sd-toast"+if(leaving)" leaving" else "",key=n.id(),style="border-left-color:${n.kind().color};"){
                                div(className="sd-toast-row"){
                                    div(className="sd-toast-icon",style="border-color:${n.kind().color};"){
                                        if(n.item()!=null)item(SafeDriftClient.observed.icon(n.item().asRow(),n.section()),className="sd-toast-skin",decorations=false)
                                        else img("safedrift:logo-hd.png",className="sd-toast-logo")
                                    }
                                    div(className="sd-toast-copy"){
                                        div(className="sd-toast-kicker",style="color:${n.kind().color};"){+n.kind().label.uppercase(java.util.Locale.ROOT)}
                                        div(className="sd-toast-title"){+n.title()}
                                        div(className="sd-toast-detail"){+n.detail()}
                                    }
                                }
                                div(className="sd-toast-track"){div(className="sd-toast-fill",style="width:${(100*(1-age.toDouble()/n.duration())).coerceIn(0.0,100.0)}%;background-color:${n.kind().color};"){}}
                            }
                        }
                    }
                }
                signature=stamp
            }
            val scale=minOf(1f,(g.guiWidth()-12f)/184f,(g.guiHeight()-12f)/max(60f,rows.size*60f))
            if(scale<.35f)return
            val h=max(doc.height,rows.size*56f)*scale
            val corner=c.notificationCorner()
            val x=if(corner.endsWith("RIGHT"))g.guiWidth()-184f*scale-6f else 6f
            val y=if(corner.startsWith("BOTTOM"))max(5f,g.guiHeight()-h-6f) else 6f
            doc.draw(g,x,y,scale)
        }catch(e:RuntimeException){failed=true;org.slf4j.LoggerFactory.getLogger("SafeDrift").warn("SafeDrift notifications disabled",e)}
    }
}
