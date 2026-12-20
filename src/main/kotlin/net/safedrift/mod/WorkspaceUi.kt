package net.safedrift.mod

import net.minecraft.client.Minecraft
import net.sbo.guilib.core.dom.component
import net.sbo.guilib.core.dsl.*
import net.sbo.guilib.fabric.GuiLib
import java.util.Locale

/** Original SafeDrift UI built on GuiLib; rendering native items from scoped catalog metadata. */
object WorkspaceUi {
    internal var startChecklist=false
        private set
    @JvmStatic fun open()=openAt(false)
    @JvmStatic fun openChecklist()=openAt(true)
    private fun openAt(checklist:Boolean) {
        startChecklist=checklist
        val mc = Minecraft.getInstance()
        val scale = workspaceScale(mc)
        GuiLib.open(Workspace, stylesheets = listOf("safedrift:ui/workspace.css"),
            title = "SafeDrift", scale = scale, pauseGame = false, blurBackground = true)
    }
}

private enum class Page(val label: String, val description: String) {
    OVERVIEW("Overview", "Your selected profile"),
    ACCESSORIES("Accessories", "Magical Power and upgrades"),
    ATTRIBUTES("Attributes", "Shard and fusion upgrades"),
    PETS("Pets", "Missing pet tiers"),
    CHECKLIST("Checklist", "Your purchase plan"),
    NOTIFICATIONS("Notifications", "Recent SafeDrift activity"),
    SETTINGS("Settings", "Sync and HUD preferences"),
    DEVELOPMENT("Development", "Owner service")
}
private fun Page.section() = name.lowercase(Locale.ROOT)
private fun workspaceScale(mc: Minecraft): Float {
    val window = mc.window
    return (minOf(window.width / 850f, window.height / 510f) * SafeDriftClient.config.workspaceSize() / 100f).coerceIn(0.5f, 4.5f)
}
private fun account() = SafeDriftClient.username(Minecraft.getInstance())
private fun isOwner() = OwnerDevelopmentClient.owner(account())
private fun active() = SafeDriftClient.hypixel(Minecraft.getInstance())
private fun status(): String {
    val c = SafeDriftClient.config
    return when {
        !c.automaticSync -> "Sync paused"
        !c.serviceAvailable() -> "Data service not connected"
        !active() -> "Join Hypixel to sync"
        else -> SafeDriftClient.tracker.status
    }
}
private data class View(
    val account: String, val data: TrackerData.Snapshot?, val status: String, val loading: Boolean,
    val owner: Boolean, val paired: Boolean, val devStatus: String, val devMessage: String,
    val devBusy: Boolean, val needsKey: Boolean, val service: Boolean, val scale: Float, val motion: Boolean
)
private fun currentView(): View {
    val t = SafeDriftClient.tracker
    val d = SafeDriftClient.development
    val username = account()
    val owner = OwnerDevelopmentClient.owner(username)
    // Never display cached data that belongs to another signed-in account.
    val data = t.data?.takeIf { it.player().equals(username, ignoreCase = true) }
    return View(username, data, status(), t.loading, owner, owner && d.paired(),
        if (owner) d.status() else "", if (owner) d.message else "",
        owner && d.busy, owner && d.needsKey(), SafeDriftClient.config.serviceAvailable(), workspaceScale(Minecraft.getInstance()), SafeDriftClient.config.motion)
}

private val Workspace = component("SafeDriftWorkspace") {
    var view by useState(currentView())
    var page by useState(if(WorkspaceUi.startChecklist)Page.CHECKLIST else Page.OVERVIEW)
    var notice by useState("")
    var shopRevision by useState(PurchaseOverlay.list().revision())
    useInterval(400L) { view = currentView(); shopRevision = PurchaseOverlay.list().revision() }
    useScreenScale(view.scale)
    useEffect(notice) { if (notice.isNotBlank()) setTimeout(4500L) { notice = "" } }
    val visiblePage = if (page == Page.DEVELOPMENT && !view.owner) Page.OVERVIEW else page
    fun navigate(next: Page) {
        if (next == Page.DEVELOPMENT && !isOwner()) return
        notice = ""
        page = next
        if (next == Page.DEVELOPMENT) SafeDriftClient.development.check(account(), SafeDriftClient.config)
    }
    div(className = if (view.motion) "workspace motion" else "workspace reduced-motion") {
        div(className = "header") {
            div(className = "brand") {
                div(className = "logo-tile") { img("safedrift:logo-hd.png", className = "logo") }
                div {
                    div(className = "brand-name") { +"SafeDrift" }
                    div(className = "brand-subtitle") { +"SKYBLOCK" }
                }
            }
            connectionBadge(view)
            div(className = "identity") {
                div(className = "account") { +view.account }
                div(className = "muted small") { +(view.data?.profile() ?: "Profile pending") }
            }
            Minecraft.getInstance().player?.let { playerHead(it, className = "header-head") }
            button(className = "close", title = "Close workspace", onClick = { GuiLib.close() }) { +"×" }
        }
        div(className = "workspace-main") {
            div(className = "sidebar") {
                div(className = "nav-group") { +"PROGRESSION" }
                for (p in Page.entries.filter { it != Page.DEVELOPMENT && it != Page.SETTINGS && it != Page.CHECKLIST && it != Page.NOTIFICATIONS }) {
                    nav(p, visiblePage, false) { navigate(p) }
                }
                div(className = "nav-group") { +"SHOPPING" }
                button(className=if(visiblePage==Page.CHECKLIST)"nav active" else "nav",onClick={navigate(Page.CHECKLIST)}) {
                    span { +"☷" };span { +"Checklist" }
                    if(shopRevision>=0&&PurchaseOverlay.list().remaining()>0)span(className="shopping-badge"){+PurchaseOverlay.list().remaining().toString()}
                }
                div(className = "sidebar-spacer") {}
                div(className = "nav-group") { +"PREFERENCES" }
                if (view.owner) nav(Page.DEVELOPMENT, visiblePage, view.needsKey) { navigate(Page.DEVELOPMENT) }
                button(className=if(visiblePage==Page.NOTIFICATIONS)"nav active" else "nav",onClick={navigate(Page.NOTIFICATIONS)}){span{+"◉"};span{+"Notifications"}}
                nav(Page.SETTINGS, visiblePage, false) { navigate(Page.SETTINGS) }
                div(className = "version") { +"v0.1.10" }
            }
            div(className = if (visiblePage in listOf(Page.ACCESSORIES, Page.ATTRIBUTES, Page.PETS)) "main ledger-main" else "main", key = visiblePage.name) {
                div(className = "page-heading") {
                    div(className = "heading-text") {
                        div(className = "page-title") { +visiblePage.label }
                        if (visiblePage in listOf(Page.SETTINGS, Page.DEVELOPMENT)) div(className = "muted small") { +visiblePage.description }
                    }
                    if (visiblePage !in listOf(Page.DEVELOPMENT, Page.SETTINGS, Page.CHECKLIST, Page.NOTIFICATIONS)) {
                        button(className = "secondary", disabled = !view.service || view.loading || !SafeDriftClient.config.automaticSync,
                            onClick = {
                                notice = if (!active()) "Join Hypixel to refresh your profile."
                                else if (SafeDriftClient.tracker.requestRefresh(account(), SafeDriftClient.config)) "Refreshing profile…"
                                else "Please wait before refreshing again."
                                view = currentView()
                            }) { +(if (view.loading) "Refreshing…" else "Refresh") }
                    }
                }
                if (view.data?.serviceVersion()?.let { it.isBlank() || it in listOf("0.1.6", "0.1.7", "0.1.8") } == true && visiblePage !in listOf(Page.SETTINGS, Page.DEVELOPMENT)) {
                    div(className = "tracker-warning") { +"Backend update needed. Upgrade the SafeDrift Mod service for verified purchase quantities and shopping routes." }
                }
                when (visiblePage) {
                    Page.CHECKLIST -> Checklist(view, key = "${view.account}:${view.data?.profile()}:${view.data?.mode()}")
                    Page.NOTIFICATIONS -> NotificationHistory(Unit)
                    Page.OVERVIEW -> Overview(OverviewProps(view, ::navigate))
                    Page.ACCESSORIES, Page.ATTRIBUTES, Page.PETS ->
                        Tracker(TrackerProps(visiblePage, view), key = "${visiblePage.name}:${view.account}:${view.data?.profile()}:${view.data?.mode()}")
                    Page.SETTINGS -> Settings(view, key = view.account)
                    Page.DEVELOPMENT -> Development(view, key = "${view.account}:${view.paired}")
                }
                if (notice.isNotBlank()) div(className = "notice floating-notice") { +notice }
            }
        }
    }
}

private fun NodeBuilder.nav(page: Page, selected: Page, needsKey: Boolean, action: () -> Unit) {
    button(className = if (page == selected) "nav active" else "nav", onClick = { action() }) {
        item(SafeDriftClient.observed.icon("", page.section()), className = "nav-icon", decorations = false)
        span { +page.label }
        if (needsKey) span(className = "status-wait") { +"!" }
    }
}

private fun NodeBuilder.connectionBadge(view: View) {
    val good = view.status == "Synced" && !view.loading
    val title = when {
        view.loading -> "Syncing"
        good -> "Synced"
        view.data != null -> "Cached"
        !SafeDriftClient.config.automaticSync -> "Paused"
        !active() -> "Offline"
        else -> "Not connected"
    }
    val age = view.data?.let { ((System.currentTimeMillis()/1000-it.refreshedAt())/60).coerceAtLeast(0) }
    tooltip(view.status + (age?.let { " · Updated ${it}m ago" } ?: "")) {
        div(className = if (good) "connection connected" else "connection") {
            span(className = if (good) "status-good" else "status-wait") { +"●" }
            span { +title }
        }
    }
}

private data class OverviewProps(val view: View, val navigate: (Page) -> Unit)
private val Overview = component<OverviewProps>("Overview") { props ->
    val data = props.view.data
    val section = data?.sections()?.get("overview")
    val metrics = section?.metrics().orEmpty()
    fun value(label: String) = metrics.firstOrNull { it.label() == label }?.value()?.takeUnless { it == "Unavailable" } ?: "—"
    scroll(className = "page-scroll overview-content") {
        div(className = "profile-card") {
            div(className = "hero-content") {
                div(className = "avatar-frame") {
                    Minecraft.getInstance().player?.let { playerHead(it, className = "profile-head") }
                }
                div(className = "profile-copy") {
                    div(className = "eyebrow") { +"SELECTED PROFILE" }
                    div(className = "profile-name") { +(data?.profile() ?: "Profile pending") }
                    div(className = "hero-meta") { +(props.view.account + if (data != null) " · " + data.mode().replace('_',' ').replaceFirstChar { it.uppercase() } else "") }
                }
                div(className = "level-block") {
                    div(className = "muted small") { +"SKYBLOCK LEVEL" }
                    div(className = "hero-value") { +value("SkyBlock Level") }
                }
            }
            if (data == null) div(className = "hero-message") { +props.view.status }
        }
        div(className = "metrics overview-metrics") {
            metric("Magical Power", value("Magical Power"))
            metric("Accessory bag", value("Observed bag items"))
            metric("Profile sync", data?.let { "${((System.currentTimeMillis()/1000-it.refreshedAt())/60).coerceAtLeast(0)}m ago" } ?: "Pending")
        }
        div(className = "section-title") { +"Progression" }
        div(className = "tracker-cards") {
            for (p in listOf(Page.ACCESSORIES, Page.ATTRIBUTES, Page.PETS)) {
                val progress = data?.sections()?.get(p.section())?.completion()
                button(className = "tracker-card", onClick = { props.navigate(p) }) {
                    div(className = "tracker-card-head") {
                        div(className = "tracker-icon-frame") {
                            item(SafeDriftClient.observed.icon("", p.section()), className = "card-icon", decorations = false)
                        }
                        span(className = "arrow") { +"›" }
                    }
                    div(className = "card-title") { +p.label }
                    div(className = "progress-value") {
                        +(progress?.let { "${it.completed()} / ${it.total()}" } ?: "—")
                    }
                    div(className = "progress-track") {
                        if (progress != null) div(className = "progress-fill", style = "width: ${progress.completed()*100.0/progress.total()}%;") {}
                    }
                    div(className = "muted small") { +(progress?.basis() ?: "Awaiting verified data") }
                }
            }
        }
    }
}
private fun NodeBuilder.metric(label: String, value: String) {
    div(className = "metric") {
        div(className = "muted small") { +label }
        div(className = "metric-value") { +value }
    }
}

private data class TrackerProps(val page: Page, val view: View)
private val Tracker = component<TrackerProps>("Tracker") { props ->
    var query by useState("")
    var all by useState(false)
    var sortName by useState(false)
    var scrollRow by useState(0)
    var selected by useState<String?>(null)
    var marketNotice by useState("")
    var picked by useState(setOf<String>())
    val list=PurchaseOverlay.list()
    fun rowKey(r:TrackerData.Row)=r.id()+":"+r.name()+":"+r.action()
    fun prepare(r:TrackerData.Row):Boolean {
        val snapshot=props.view.data?:return false
        list.bind(snapshot)
        if(r.shopping().size==1){
            val entry=list.single(props.page.section(),r,snapshot.refreshedAt())?:return false
            list.focus(entry);list.addFocus()
            return PurchaseOverlay.navigate(entry,true,true)
        }
        if(r.shopping().isNotEmpty()){
            list.add(props.page.section(),r,snapshot.refreshedAt())
            list.showQueue()
            return PurchaseOverlay.navigate(list.entries().firstOrNull{!it.done()&&it.group()==props.page.section()+":"+r.id()+":"+r.action()},false,true)
        }
        return false
    }
    val section = props.view.data?.sections()?.get(props.page.section())
    val rows = section?.rows().orEmpty()
    val selectedRows=rows.filter{rowKey(it) in picked&&!it.complete()&&it.shopping().isNotEmpty()}
    fun addSelected(buy:Boolean){
        val snap=props.view.data?:return
        list.bind(snap)
        val n=selectedRows.sumOf{list.add(props.page.section(),it,snap.refreshedAt())}
        if(n>0){list.showQueue();SafeDriftNotifications.post(NotificationCenter.Kind.INFO,"Checklist updated","Added $n purchase line(s).",null,"")}
        marketNotice=if(n>0)"" else "Already on checklist or list full."
        if(buy){
            list.showQueue()
            if(!PurchaseOverlay.navigate(list.entries().firstOrNull{e->!e.done()&&selectedRows.any{r->e.group()==props.page.section()+":"+r.id()+":"+r.action()}},true,true))marketNotice="No market item available."
        }
        picked=emptySet()
    }
    val chosen = rows.firstOrNull { it.id() + ":" + it.name() == selected }
    val filtered = useMemo(rows, query, all, sortName) {
        rows.filter {
            (all || !it.complete()) && (it.name() + " " + it.action() + " " + it.rarity()).contains(query, ignoreCase = true)
        }.let { if (sortName) it.sortedBy { r -> r.name().lowercase(Locale.ROOT) } else it }
    }
    val start = (scrollRow - 5).coerceIn(0, (filtered.size - 36).coerceAtLeast(0))
    val end = (start + 36).coerceAtMost(filtered.size)
    if (chosen != null) {
        scroll(className = "page-scroll", key = "detail") {
            button(className = "secondary back", onClick = { selected = null; marketNotice = ""; scrollRow = 0 }) { +"‹ Back to upgrades" }
            div(className = "detail-card") {
                div(className = "detail-heading") {
                    item(SafeDriftClient.observed.icon(chosen, props.page.section()), className = "large-icon", decorations = false)
                    div(className = "card-copy") {
                        div(className = "detail-title", style = rarity(chosen.rarity())) { +chosen.name() }
                        div(className = "muted") { +chosen.action() }
                    }
                }
                div(className = "metrics") {
                    metric("Cost", TrackerData.coins(chosen.cost()))
                    metric("Progress", chosen.progress().ifBlank { "—" })
                    if (chosen.efficiency() != null) metric("Coins / MP", TrackerData.coins(chosen.efficiency()))
                    if (chosen.cumulative() != null) metric("Up to here", TrackerData.coins(chosen.cumulative()))
                }
                if(!chosen.complete()&&chosen.shopping().isNotEmpty()){
                    div(className="section-title"){+"Purchase plan"}
                    for(p in chosen.shopping()) div(className="shopping-plan-line"){
                        item(SafeDriftClient.observed.icon(p.asRow(),props.page.section()),className="row-icon",decorations=false)
                        div(className="row-main"){div(style=rarity(p.rarity())){+p.name()};div(className="muted small"){+(p.market().replaceFirstChar{it.uppercase()}+" · ×"+p.quantity())}}
                        span(className="coin"){+TrackerData.coins(p.cost())}
                    }
                    div(className="shopping-actions"){
                        button(className="secondary",onClick={
                            val snap=props.view.data
                            if(snap!=null){list.bind(snap);val n=list.add(props.page.section(),chosen,snap.refreshedAt());if(n>0)list.showQueue();marketNotice=if(n>0)"Added $n purchase line(s)." else "Already on checklist or list full."}
                        }){+"+ Add to checklist"}
                        button(className="primary",onClick={if(!prepare(chosen))marketNotice="Market navigation unavailable. Join Hypixel and refresh."}){+if(chosen.shopping().size==1)"Open market ›" else "Buy ingredients ›"}
                    }
                }else if(!chosen.complete()){
                    div(className="muted small"){+"No verified purchase route available. Review the acquisition details."}
                }
                if (marketNotice.isNotBlank()) div(className = "notice") { +marketNotice }
                if (chosen.details().isNotEmpty()) {
                    div(className = "section-title") { +"Upgrade details" }
                    for (line in chosen.details()) div(className = "detail-line") { +line }
                }
            }
        }
    } else if (section == null) {
        div(className = "empty") {
            item(SafeDriftClient.observed.icon("", props.page.section()), className = "large-icon", decorations = false)
            div(className = "section-title") { +"Waiting for profile data" }
            div(className = "muted") { +props.view.status }
        }
    } else {
        if (section.metrics().isNotEmpty()) div(className = "metrics compact-metrics") {
            for (m in section.metrics().take(3)) metric(m.label(), m.value())
        }
        div(className = "toolbar") {
            input(className = "search", value = query, placeholder = "Search upgrades…", maxLength = 80,
                onChange = { query = it.value; scrollRow = 0 })
            button(className="primary shopping-add",disabled=selectedRows.isEmpty(),onClick={addSelected(false)}){+("+ Add to checklist"+if(selectedRows.isNotEmpty())" (${selectedRows.size})" else "")}
            button(className = if (all) "secondary chosen" else "secondary", onClick = { all = !all; scrollRow = 0 }) {
                +(if (all) "All items" else "Missing only")
            }
            button(className = "secondary", onClick = { sortName = !sortName; scrollRow = 0 }) { +(if (sortName) "A–Z" else if (props.page == Page.ACCESSORIES) "Coins / MP" else "Plan order") }
        }
        if(selectedRows.isNotEmpty())div(className="shopping-selection top-selection"){
            span(className="shopping-count"){+"${selectedRows.size}"}
            div(className="row-main"){
                div(className="card-title"){+"${selectedRows.size} selected"}
                div(className="muted small"){+((if(selectedRows.any{it.cost()==null})"Known subtotal: " else "Estimate: ")+TrackerData.coins(selectedRows.mapNotNull{it.cost()}.sum()))}
            }
            button(className="secondary",onClick={picked=emptySet()}){+"Clear"}
            button(className="primary",onClick={addSelected(true)}){+"Purchase selected ↗"}
        }
        if (section.note().isNotBlank()) {
            val warning = listOf("unavailable", "stale", "review", "withheld", "fallback", "incomplete", "may not apply").any { section.note().contains(it, ignoreCase = true) }
            if (warning) div(className = "tracker-warning") { +section.note() }
        }
        div(className = "table-head") {
            div(className = "row-main table-count") {
                span { +"${filtered.size} ${if (all) "items" else "upgrades"}" }
                tooltip(section.note() + if (props.page != Page.PETS) " Up to here follows the original plan order." else "") { span(className = "pricing-info") { +"ⓘ" } }
            }
            span(className = "row-status") { +"Upgrade" }
            if (props.page != Page.PETS) span(className = "row-total") { +"Up to here" }
            span(className = "row-cost") { +"Price" }
            span(className = "row-chevron") { +"" }
        }
        // Window only the visible area plus overscan. The spacer heights preserve the
        // full scroll range without asking the game to render hundreds of skulls per frame.
        scroll(className = "row-list", key = "list:$query:$all:$sortName",
            onScroll = { scrollRow = (it.scrollTop / 24f).toInt().coerceAtLeast(0) }) {
            if (filtered.isEmpty()) div(className = "empty") { +"No matching upgrades." }
            if (start > 0) div(className = "ledger-spacer", key = "top-spacer", style = "height: ${start * 24 - 1}px;") {}
            for (i in start until end) {
                val row = filtered[i]
                val canBuy=!row.complete()&&row.shopping().isNotEmpty()
                val checked=rowKey(row) in picked
                div(className="upgrade-row"+if(checked)" selected-shopping" else "",key=rowKey(row)){
                    // Separate sibling controls: checkbox selection never opens the detail view.
                    button(className="ledger-checkbox"+if(checked)" checked" else "",title=if(canBuy)"Select ${row.name()}" else "No verified purchase route",disabled=!canBuy,onClick={picked=if(checked)picked-rowKey(row) else picked+rowKey(row)}){+if(checked)"✓" else ""}
                    button(className="ledger-detail",title=row.name(),onClick={selected=row.id()+":"+row.name();marketNotice=""}){

                    div(className = "item-frame", style = "border-color: #%06x;".format(Theme.rarity(row.rarity()) and 0xffffff)) {
                        item(SafeDriftClient.observed.icon(row, props.page.section()), className = "row-icon", decorations = false)
                    }
                    div(className = "row-main") {
                        div(className = "row-name", style = rarity(row.rarity())) { +row.name() }
                    }
                    div(className = "row-status") {
                        div(className = if (row.complete()) "ledger-action owned" else if (row.cost() == null) "ledger-action unpriced" else "ledger-action") { +row.action() }
                        if (row.progress().isNotBlank()) div(className = "ledger-progress") { +row.progress() }
                    }
                    if (props.page != Page.PETS) div(className = "row-total muted small") { +TrackerData.coins(row.cumulative()) }
                    div(className = "row-cost") {
                        div(className = "coin") { +TrackerData.coins(row.cost()) }
                        div(className = "muted small") {
                            +(row.efficiency()?.let { TrackerData.coins(it) + "/MP" }
                                ?: "")
                        }
                    }
                    span(className = "row-chevron arrow") { +"›" }
                    }
                }
            }
            if (end < filtered.size) div(className = "ledger-spacer", key = "bottom-spacer", style = "height: ${(filtered.size - end) * 24 - 1}px;") {}
        }
        if(marketNotice.isNotBlank())div(className="notice floating-notice"){+marketNotice}
    }
}
private fun rarity(value: String) = "color: #%06x;".format(Theme.rarity(value) and 0xffffff)

private val Settings = component<View>("Settings") { view ->
    val c = SafeDriftClient.config
    var sync by useState(c.automaticSync)
    var hud by useState(c.hud)
    var pos by useState(c.hudX to c.hudY)
    var size by useState(c.workspaceSize())
    var motion by useState(c.motion)
    var notice by useState("")
    var shopScale by useState(c.shoppingScale())
    var receiptDetection by useState(c.autoPurchaseDetection)
    var notify by useState(c.notifications)
    var notifySound by useState(c.notificationSound)
    var duration by useState(c.notificationSeconds())
    var corner by useState(c.notificationCorner())
    fun save() { notice = if (c.save()) "Preferences saved" else "Changed for this session; could not save." }
    fun move(dx: Int, dy: Int) {
        val w = Minecraft.getInstance().window
        c.hudX = (c.hudX + dx).coerceIn(0, (w.guiScaledWidth - 150).coerceAtLeast(0))
        c.hudY = (c.hudY + dy).coerceIn(0, (w.guiScaledHeight - 31).coerceAtLeast(0))
        pos = c.hudX to c.hudY; save()
    }
    scroll(className = "page-scroll") {
        div(className = "section-title") { +"Appearance" }
        div(className = "setting-card") {
            div(className = "setting-row") {
                div(className = "card-copy") {
                    div(className = "card-title") { +"Workspace size" }
                    div(className = "muted small") { +"Independent of Minecraft GUI scale." }
                }
                div(className = "size-options") {
                    for ((label, preset) in listOf("Compact" to 85, "Default" to 100, "Large" to 115)) {
                        button(className = if (size == preset) "secondary chosen" else "secondary", onClick = {
                            c.workspaceSize = preset; size = preset; save()
                        }) { +label }
                    }
                }
            }
            div(className = "setting-row") {
                div(className = "card-copy") {
                    div(className = "card-title") { +"Interface animations" }
                    div(className = "muted small") { +"Subtle page entries and transitions." }
                }
                switch(checked = motion, onChange = { c.motion = it.checked; motion = it.checked; save() })
            }
        }
        div(className="section-title"){+"Shopping window"}
        div(className="setting-card"){
            div(className="setting-row"){
                div(className="card-copy"){div(className="card-title"){+"Shopping overlay scale"};div(className="muted small"){+"Saved across sessions."}}
                div(className="size-options"){
                    for((label,preset) in listOf("Compact" to 75,"Default" to 100,"Large" to 125))button(className=if(shopScale==preset)"secondary chosen" else "secondary",onClick={c.shoppingScale=preset;shopScale=preset;save()}){+label}
                }
            }
            div(className="setting-row"){
                div(className="card-copy"){div(className="card-title"){+"Position and cursor"};div(className="muted small"){+("Drag title bar in menus, or press "+(SafeDriftClient.cursorKey?.translatedKeyMessage?.string?:"K")+" · change in Minecraft Controls.")}}
                button(className="secondary",onClick={c.resetShopping();shopScale=c.shoppingScale();save()}){+"Reset window"}
            }
            div(className="setting-row"){
                div(className="card-copy"){div(className="card-title"){+"Detect completed purchases"};div(className="muted small"){+"Passive success receipts and verified inventory changes."}}
                switch(checked=receiptDetection,onChange={c.autoPurchaseDetection=it.checked;receiptDetection=it.checked;save()})
            }
        }
        div(className="section-title"){+"Notifications"}
        div(className="setting-card"){
            div(className="setting-row"){div(className="card-copy"){div(className="card-title"){+"Show notifications"};div(className="muted small"){+"Shopping, sync and development status."}};switch(checked=notify,onChange={c.notifications=it.checked;notify=it.checked;save()})}
            div(className="setting-row"){div(className="card-copy"){div(className="card-title"){+"Notification sound"}};switch(checked=notifySound,onChange={c.notificationSound=it.checked;notifySound=it.checked;save()})}
            div(className="setting-row"){div(className="card-copy"){div(className="card-title"){+"Duration"}};div(className="size-options"){for(sec in listOf(3,4,6,8))button(className=if(duration==sec)"secondary chosen" else "secondary",onClick={c.notificationSeconds=sec;duration=sec;save()}){+"${sec}s"}}}
            div(className="setting-row"){div(className="card-copy"){div(className="card-title"){+"Position"}};div(className="size-options"){for((short,value) in listOf("TL" to "TOP_LEFT","TR" to "TOP_RIGHT","BL" to "BOTTOM_LEFT","BR" to "BOTTOM_RIGHT"))button(className=if(corner==value)"secondary chosen" else "secondary",onClick={c.notificationCorner=value;corner=value;save()}){+short}}}
            button(className="secondary back",onClick={SafeDriftNotifications.post(NotificationCenter.Kind.INFO,"SafeDrift notifications","Your notification settings are ready.",null,"")}){+"Test notification"}
        }
        div(className = "section-title") { +"Data & privacy" }
        div(className = "setting-card") {
            div(className = "setting-row") {
                div(className = "card-copy") {
                    div(className = "card-title") { +"Automatic profile sync" }
                    div(className = "muted") { +"Uses your signed-in Minecraft account." }
                }
                switch(checked = sync, onChange = {
                    c.automaticSync = it.checked; sync = it.checked
                    SafeDriftClient.tracker.clear()
                    if (c.syncAllowed() && active()) SafeDriftClient.tracker.tick(account(), c, false)
                    save()
                })
            }
            div(className = "muted small") { +view.status }
        }
        div(className = "setting-card") {
            div(className = "setting-row") {
                div(className = "card-copy") {
                    div(className = "card-title") { +"Profile HUD" }
                    div(className = "muted") { +"Display profile and Magical Power in-game." }
                }
                switch(checked = hud, onChange = { c.hud = it.checked; hud = it.checked; save() })
            }
            div(className = "setting-row") {
                div(className = "card-copy") {
                    div(className = "card-title") { +"HUD position" }
                    div(className = "muted small") { +"X ${pos.first} · Y ${pos.second}" }
                }
                div(className = "hud-controls") {
                    button(className = "secondary", onClick = { move(-12, 0) }) { +"←" }
                    button(className = "secondary", onClick = { move(0, -12) }) { +"↑" }
                    button(className = "secondary", onClick = { move(0, 12) }) { +"↓" }
                    button(className = "secondary", onClick = { move(12, 0) }) { +"→" }
                }
            }
            button(className = "secondary back", onClick = { c.hudX = 8; c.hudY = 8; pos = 8 to 8; save() }) { +"Reset position" }
        }
        if (notice.isNotBlank()) div(className = "notice") { +notice }
    }
}
private val Development = component<View>("Development") { view ->
    var credential by useState("")
    val d = SafeDriftClient.development
    if (view.owner) scroll(className = "page-scroll") {
        div(className = "setting-card") {
            div(className = "section-title") { +"Owner development" }
            div(className = "muted") { +view.account }
            div(className = if (view.needsKey) "status-wait" else "status-text") { +(if (view.service) view.devStatus else "Owner service pending deployment") }
            if (view.service) {
                div(className = "field-label") { +(if (view.paired) "Hypixel development key" else "Owner pairing token") }
                input(type = "password", value = credential, maxLength = 128, disabled = view.devBusy,
                    placeholder = if (view.paired) "Paste new development key" else "Paste pairing token",
                    onChange = { credential = it.value }, className = "credential")
                button(className = "primary", disabled = view.devBusy || credential.isBlank(), onClick = {
                    if (isOwner() && !d.busy) {
                        val value = credential.trim(); credential = ""
                        if (view.paired) d.submit(account(), SafeDriftClient.config, value)
                        else d.pair(account(), SafeDriftClient.config, value)
                    }
                }) { +(if (view.devBusy) "Contacting service…" else if (view.paired) "Validate & save key" else "Pair owner service") }
                if (view.paired) div(className = "toolbar") {
                    button(className = "secondary", disabled = view.devBusy, onClick = {
                        if (isOwner()) {
                            d.check(account(), SafeDriftClient.config)
                            if (active() && SafeDriftClient.config.syncAllowed()) SafeDriftClient.tracker.requestRefresh(account(), SafeDriftClient.config)
                        }
                    }) { +"Check status" }
                    button(className = "secondary", disabled = view.devBusy, onClick = {
                        if (isOwner()) { credential = ""; d.unpair(account()) }
                    }) { +"Unpair" }
                }
                div(className = "muted small") { +"Development keys are validated and stored on the authenticated owner service, not in the mod." }
                if (view.devMessage.isNotBlank()) div(className = "notice") { +view.devMessage }
            } else div(className = "muted") { +"Key management is enabled when the authenticated service is deployed." }
        }
    }
}

private val Checklist=component<View>("Checklist"){view->
    val list=PurchaseOverlay.list()
    var revision by useState(list.revision())
    var message by useState("")
    useInterval(180L){revision=list.revision()}
    val entries=if(revision>=0)list.products() else emptyList()
    val pending=entries.filter{!it.done()}
    div(className="shopping-selection"){
        span(className="shopping-count"){+pending.size.toString()}
        div(className="row-main"){
            div(className="card-title"){+"${list.completed()} completed · ${pending.size} remaining"}
            div(className="muted small"){+((if(pending.any{it.partialPrice()})"Known subtotal: " else "Remaining estimate: ")+TrackerData.coins(pending.sumOf{it.knownCost()}))}
        }
        button(className="secondary",disabled=pending.isEmpty(),onClick={list.showQueue();GuiLib.close()}){+"Show overlay"}
        button(className="primary",disabled=pending.isEmpty(),onClick={list.showQueue();if(!PurchaseOverlay.navigate(pending.firstOrNull()?.next(),true,true))message="Market navigation unavailable."}){+"Purchase next ↗"}
    }
    scroll(className="page-scroll"){
        if(entries.isEmpty())div(className="empty"){+"No items yet. Select upgrades and add them to the checklist."}
        for(e in entries){
            val p=e.purchase()
            div(className="shopping-plan-line"+if(e.done())" shopping-done" else "",key=e.key()){
                item(SafeDriftClient.observed.icon(p.asRow(),e.first().section()),className="shopping-list-icon",decorations=false)
                div(className="row-main"){div(className="card-title",style=rarity(p.rarity())){+p.name()};div(className="muted small"){+"${p.market()} · ×${e.left()} · ${e.target()}"}}
                span(className="coin"){+if(e.partialPrice())(if(e.knownCost()>0)TrackerData.coins(e.knownCost())+"+" else "—") else TrackerData.coins(e.total())}
                button(className="primary",disabled=e.done(),onClick={list.showQueue();if(!PurchaseOverlay.navigate(e.next(),true,true))message="Market navigation unavailable."}){+"Purchase ↗"}
                button(className="secondary",disabled=e.done(),title="Mark completed manually",onClick={PurchaseOverlay.complete(e.key());revision=list.revision()}){+if(e.done())"✓" else "□ Done"}
                button(className="secondary",title="Remove",onClick={list.removeProduct(e.key());revision=list.revision()}){+"×"}
            }
        }
    }
    if(message.isNotBlank())div(className="notice"){+message}
}

private val NotificationHistory=component<Unit>("NotificationHistory"){
    var history by useState(SafeDriftNotifications.history())
    useInterval(300L){history=SafeDriftNotifications.history()}
    div(className="shopping-selection"){
        div(className="row-main"){div(className="card-title"){+"Recent activity"};div(className="muted small"){+"${history.size} notifications this session"}}
        button(className="secondary",disabled=history.isEmpty(),onClick={SafeDriftNotifications.clearHistory();history=emptyList()}){+"Clear history"}
    }
    scroll(className="page-scroll"){
        if(history.isEmpty())div(className="empty"){+"No notifications yet."}
        for(n in history){
            div(className="shopping-plan-line",key=n.id(),style="border-left-color:${n.kind().color};"){
                if(n.item()!=null)item(SafeDriftClient.observed.icon(n.item().asRow(),n.section()),className="shopping-list-icon",decorations=false)
                else img("safedrift:logo-hd.png",className="shopping-list-icon")
                div(className="row-main"){
                    div(className="muted small",style="color:${n.kind().color};"){+n.kind().label}
                    div(className="card-title"){+n.title()}
                    div(className="muted small"){+n.detail()}
                }
            }
        }
    }
}
