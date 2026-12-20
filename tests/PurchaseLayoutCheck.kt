import net.sbo.guilib.core.css.*
import net.sbo.guilib.core.dom.*
import net.sbo.guilib.core.layout.*
import net.sbo.guilib.core.dsl.*

fun main(){
    fun css(path:String,origin:Origin=Origin.AUTHOR)=CssParser.parseStylesheet(object{}.javaClass.getResourceAsStream(path)!!.bufferedReader().readText(),origin=origin)
    val ua=css("/assets/guilib/css/ua.css",Origin.USER_AGENT)
    val theme=css("/assets/safedrift/ui/purchase.css")
    val measure=object:TextMeasurer{
        override fun width(text:String,style:TextStyle)=text.length*style.fontSize*.55f
        override fun metrics(style:TextStyle)=FontMetrics(style.fontSize*.8f,style.fontSize*.2f,style.fontSize*1.15f)
    }
    val fixture=component("QueueFixture"){
        div(id="shop-panel",className="purchase-panel reduced"){
            div(id="shop-header",className="purchase-header"){div(className="purchase-logo"){};div(className="purchase-grow"){div(className="purchase-title"){+"Shopping checklist"};div(className="purchase-eyebrow"){+"SAFEDRIFT · SHOPPING"}}
                button(id="min",className="purchase-btn plain"){+"−"};button(id="edit",className="purchase-btn plain"){+"☷"};button(id="close",className="purchase-btn plain"){+"×"}}
            div(className="purchase-content"){
                div(className="purchase-progress"){div{div(className="purchase-title"){+"0 / 5"};div(className="purchase-muted"){+"Completed"}};div(className="purchase-track"){};span(className="purchase-eyebrow"){+"5 left"}}
                repeat(5){i->
                    div(className="purchase-row"){
                        div(className="purchase-row-top"){
                            button(id="item$i",className="purchase-row-item"){
                                div(className="purchase-art"){}
                                div(className="purchase-grow"){div(className="purchase-row-name"){+"Packmaster Shard"};div(className="purchase-row-sub"){span(className="purchase-muted"){+"×24 · BZ"};span(className="purchase-coin small"){+"1.75m"}}}
                            }
                            button(id="remove$i",className="purchase-btn plain"){+"×"}
                        }
                        div(className="purchase-actions"){button(id="purchase$i",className="purchase-btn primary"){+"Purchase ↗"};button(id="done$i",className="purchase-btn secondary"){+"□ Done"}}
                    }
                }
                div(className="purchase-summary"){div(className="purchase-grow"){div(className="purchase-muted"){+"Remaining estimate"};div(className="purchase-coin"){+"3.64m"}};button(id="next",className="purchase-btn primary"){+"Next ↗"}}
                div(className="purchase-muted"){+"Drag title bar · Open chat or use cursor key"}
            }
        }
    }
    val doc=Document(measure,listOf(ua,theme));doc.render(VComponent(fixture,Unit,null));doc.update(640f,500f)
    fun rect(id:String)=doc.body.querySelector("#"+id)!!.getBoundingClientRect()
    val panel=rect("shop-panel")
    println("Native checklist measured ${panel.width} × ${panel.height} GUI px")
    check(panel.width in 200f..205f && panel.height<440f)
    fun verify(a:String,b:String){
        val r=rect(a);val s=rect(b)
        check(r.width>0&&r.height>0&&s.width>0&&s.height>0)
        check(r.x+r.width<=s.x+1 || s.x+s.width<=r.x+1 || r.y+r.height<=s.y+1 || s.y+s.height<=r.y+1) { "Overlapping targets $a $b: $r $s" }
        for(t in listOf(r,s))check(t.x>=panel.x-1&&t.y>=panel.y-1&&t.x+t.width<=panel.x+panel.width+1&&t.y+t.height<=panel.y+panel.height+1){"Target outside panel: $t"}
    }
    verify("min","edit");verify("edit","close")
    for(i in 0..4){verify("item$i","remove$i");verify("purchase$i","done$i");verify("item$i","purchase$i")}
    doc.unmount()
    val ledger=component("LedgerFixture"){
        div(className="ledger-main",style="width:470px;"){
            div(className="upgrade-row"){button(id="check",className="ledger-checkbox"){+"✓"};button(id="detail",className="ledger-detail"){div(className="item-frame"){};div(className="row-main"){+"Fish Affinity Heirloom"};div(className="row-status"){+"Recombobulate"};div(className="row-total"){+"12m"};div(className="row-cost"){+"12m"};span(className="row-chevron"){+"›"}}}
        }
    }
    val ld=Document(measure,listOf(ua,css("/assets/safedrift/ui/workspace.css")));ld.render(VComponent(ledger,Unit,null));ld.update(640f,360f)
    val c=ld.body.querySelector("#check")!!.getBoundingClientRect();val d=ld.body.querySelector("#detail")!!.getBoundingClientRect()
    check(c.width>=10f&&c.height>=10f&&c.x+c.width<=d.x+1&&d.width>100f)
    ld.unmount()
    println("Native panel bounds, independent Purchase/Done/Remove and ledger checkbox targets passed")
}
