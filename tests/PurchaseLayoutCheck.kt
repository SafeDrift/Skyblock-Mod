import net.sbo.guilib.core.css.*
import net.sbo.guilib.core.dom.*
import net.sbo.guilib.core.layout.*
import net.sbo.guilib.core.dsl.*
fun main(){
    val ua=CssParser.parseStylesheet(object{}.javaClass.getResourceAsStream("/assets/guilib/css/ua.css")!!.bufferedReader().readText(),origin=Origin.USER_AGENT)
    val theme=CssParser.parseStylesheet(object{}.javaClass.getResourceAsStream("/assets/safedrift/ui/purchase.css")!!.bufferedReader().readText())
    val measure=object:TextMeasurer{
        override fun width(text:String,style:TextStyle)=text.length*style.fontSize*.55f
        override fun metrics(style:TextStyle)=FontMetrics(style.fontSize*.8f,style.fontSize*.2f,style.fontSize*1.15f)
    }
    val fixture=component("QueueFixture"){
        div(className="purchase-panel"){
            div(className="purchase-header"){div(className="purchase-logo"){};div(className="purchase-grow"){div(className="purchase-title"){+"Shopping checklist"};div(className="purchase-eyebrow"){+"SAFEDRIFT · MARKET"}};button(className="purchase-btn plain"){+"+"};button(className="purchase-btn plain"){+"×"}}
            div(className="purchase-content"){
                div(className="purchase-progress"){div{div(className="purchase-title"){+"0 / 5"};div(className="purchase-muted"){+"Completed"}};div(className="purchase-track"){};span(className="purchase-eyebrow"){+"5 left"}}
                repeat(5){i->
                    div(className="purchase-row"){
                        button(className="purchase-row-item",id="item$i"){
                            div(className="purchase-art"){}
                            div(className="purchase-grow"){div(className="purchase-row-name"){+"Packmaster Shard"};div(className="purchase-row-sub"){span(className="purchase-muted"){+"×24 · BZ"};span(className="purchase-coin small"){+"1.75m"}}}
                        }
                        button(className="purchase-btn plain",id="done$i"){+"○"};button(className="purchase-btn plain",id="remove$i"){+"×"}
                    }
                }
                div(className="purchase-summary"){div(className="purchase-grow"){div(className="purchase-muted"){+"Remaining estimate"};div(className="purchase-coin"){+"3.64m"}};button(className="purchase-btn plain"){+"Clear done"}}
                div(className="purchase-actions"){button(className="purchase-btn"){+"+ Add items"};button(className="purchase-btn primary"){+"Open next ›"}}
                div(className="purchase-muted"){+"Click to navigate. Check off after buying."}
            }
        }
    }
    val doc=Document(measure,listOf(ua,theme));doc.render(VComponent(fixture,Unit,null));doc.update(640f,360f)
    val box=doc.body.querySelector(".purchase-panel")!!.box
    println("Native checklist measured ${box.width} × ${box.height} GUI px")
    check(box.width<=180 && box.height<330)
    for(i in 0..4){
        val item=doc.body.querySelector("#item$i")!!.getBoundingClientRect()
        val done=doc.body.querySelector("#done$i")!!.getBoundingClientRect()
        val remove=doc.body.querySelector("#remove$i")!!.getBoundingClientRect()
        check(item.x+item.width<=done.x+1&&done.x+done.width<=remove.x+1)
    }
    doc.unmount()
    println("Five-row native checklist layout and independent open/check/remove hitboxes passed")
}
