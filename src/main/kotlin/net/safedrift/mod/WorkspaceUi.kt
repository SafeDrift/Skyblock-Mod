package net.safedrift.mod

import net.minecraft.client.Minecraft
import net.sbo.guilib.core.dom.component
import net.sbo.guilib.core.dsl.*
import net.sbo.guilib.fabric.GuiLib
import java.util.Locale

/** Original SafeDrift UI built on GuiLib; the Java tracker and owner service remain unchanged. */
object WorkspaceUi {
    @JvmStatic fun open() {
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
    SETTINGS("Settings", "Sync and HUD preferences"),
    DEVELOPMENT("Development", "Owner service")
}
private fun Page.section() = name.lowercase(Locale.ROOT)
private fun workspaceScale(mc: Minecraft): Float {
    val window = mc.window
    return minOf(window.width / 800f, window.height / 470f).coerceIn(0.5f, 4f)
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
    val devBusy: Boolean, val needsKey: Boolean, val service: Boolean, val scale: Float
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
        owner && d.busy, owner && d.needsKey(), SafeDriftClient.config.serviceAvailable(), workspaceScale(Minecraft.getInstance()))
}

private val Workspace = component("SafeDriftWorkspace") {
    var view by useState(currentView())
    var page by useState(Page.OVERVIEW)
    var notice by useState("")
    useInterval(400L) { view = currentView() }
    useScreenScale(view.scale)
    val visiblePage = if (page == Page.DEVELOPMENT && !view.owner) Page.OVERVIEW else page
    fun navigate(next: Page) {
        if (next == Page.DEVELOPMENT && !isOwner()) return
        notice = ""
        page = next
        if (next == Page.DEVELOPMENT) SafeDriftClient.development.check(account(), SafeDriftClient.config)
    }
    div(className = "workspace") {
        div(className = "header") {
            div(className = "brand") {
                img("safedrift:icon.png", className = "logo")
                div {
                    div(className = "brand-name") { +"SafeDrift" }
                    div(className = "muted small") { +"SkyBlock workspace" }
                }
            }
            div(className = "identity") {
                div(className = "account") { +view.account }
                div(className = "muted small") { +(view.data?.profile() ?: "Profile pending") }
            }
            button(className = "close", title = "Close workspace", onClick = { GuiLib.close() }) { +"×" }
        }
        div(className = "workspace-main") {
            div(className = "sidebar") {
                for (p in Page.entries.filter { it != Page.DEVELOPMENT && it != Page.SETTINGS }) {
                    nav(p, visiblePage, false) { navigate(p) }
                }
                div(className = "sidebar-spacer") {}
                if (view.owner) nav(Page.DEVELOPMENT, visiblePage, view.needsKey) { navigate(Page.DEVELOPMENT) }
                nav(Page.SETTINGS, visiblePage, false) { navigate(Page.SETTINGS) }
                div(className = "version") { +"v0.1.5" }
            }
            div(className = "main") {
                div(className = "page-heading") {
                    div(className = "heading-text") {
                        div(className = "page-title") { +visiblePage.label }
                        div(className = "muted") { +visiblePage.description }
                    }
                    if (visiblePage !in listOf(Page.DEVELOPMENT, Page.SETTINGS)) {
                        button(className = "secondary", disabled = !view.service || view.loading || !SafeDriftClient.config.automaticSync,
                            onClick = {
                                notice = if (!active()) "Join Hypixel to refresh your profile."
                                else if (SafeDriftClient.tracker.requestRefresh(account(), SafeDriftClient.config)) "Refreshing profile…"
                                else "Please wait before refreshing again."
                                view = currentView()
                            }) { +(if (view.loading) "Refreshing…" else "Refresh") }
                    }
                }
                if (visiblePage != Page.DEVELOPMENT && visiblePage != Page.SETTINGS) {
                    div(className = "statusbar") {
                        span(className = if (view.status == "Synced") "status-good" else "status-wait") { +"●" }
                        span(className = "status-text") { +view.status }
                        if (view.data != null) {
                            val data = view.data!!
                            val mins = ((System.currentTimeMillis() / 1000 - data.refreshedAt()) / 60).coerceAtLeast(0)
                            span(className = "muted small") { +"${data.mode()} · ${mins}m ago" }
                        }
                    }
                }
                when (visiblePage) {
                    Page.OVERVIEW -> Overview(OverviewProps(view, ::navigate))
                    Page.ACCESSORIES, Page.ATTRIBUTES, Page.PETS ->
                        Tracker(TrackerProps(visiblePage, view), key = "${visiblePage.name}:${view.account}:${view.data?.profile()}")
                    Page.SETTINGS -> Settings(view, key = view.account)
                    Page.DEVELOPMENT -> Development(view, key = "${view.account}:${view.paired}")
                }
                if (notice.isNotBlank()) div(className = "notice") { +notice }
            }
        }
    }
}

private fun NodeBuilder.nav(page: Page, selected: Page, needsKey: Boolean, action: () -> Unit) {
    button(className = if (page == selected) "nav active" else "nav", onClick = { action() }) {
        if (page in listOf(Page.OVERVIEW, Page.ACCESSORIES, Page.ATTRIBUTES, Page.PETS)) {
            item(SafeDriftClient.observed.icon("", page.section()), className = "nav-icon", decorations = false)
        }
        span { +page.label }
        if (needsKey) span(className = "status-wait") { +"!" }
    }
}

private data class OverviewProps(val view: View, val navigate: (Page) -> Unit)
private val Overview = component<OverviewProps>("Overview") { props ->
    scroll(className = "page-scroll") {
        div(className = "profile-card") {
            div(className = "eyebrow") { +"SELECTED PROFILE" }
            div(className = "profile-name") { +(props.view.data?.profile() ?: props.view.account) }
            div(className = "muted") {
                +(if (props.view.data != null) props.view.account + " · " + props.view.data.mode()
                else if (!props.view.service) "Live profile data will appear when the SafeDrift service is deployed."
                else "Your active account and selected profile are detected automatically.")
            }
        }
        val section = props.view.data?.sections()?.get("overview")
        if (section != null && section.metrics().isNotEmpty()) {
            div(className = "metrics") {
                for (m in section.metrics()) metric(m.label(), m.value())
            }
        }
        div(className = "section-title") { +"Progression trackers" }
        div(className = "tracker-cards") {
            for (p in listOf(Page.ACCESSORIES, Page.ATTRIBUTES, Page.PETS)) {
                val s = props.view.data?.sections()?.get(p.section())
                button(className = "tracker-card", onClick = { props.navigate(p) }) {
                    item(SafeDriftClient.observed.icon("", p.section()), className = "card-icon", decorations = false)
                    div(className = "card-copy") {
                        div(className = "card-title") { +p.label }
                        div(className = "muted small") {
                            +(if (s != null) "${s.rows().count { !it.complete() }} remaining" else p.description)
                        }
                    }
                    span(className = "arrow") { +"›" }
                }
            }
        }
        if (section != null && section.note().isNotBlank()) div(className = "muted small") { +section.note() }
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
    var index by useState(0)
    var selected by useState<String?>(null)
    var marketNotice by useState("")
    val section = props.view.data?.sections()?.get(props.page.section())
    val rows = section?.rows().orEmpty()
    val chosen = rows.firstOrNull { it.id() + ":" + it.name() == selected }
    val filtered = useMemo(rows, query, all, sortName) {
        rows.filter {
            (all || !it.complete()) && (it.name() + " " + it.action() + " " + it.rarity()).contains(query, ignoreCase = true)
        }.let { if (sortName) it.sortedBy { r -> r.name().lowercase(Locale.ROOT) } else it }
    }
    val last = ((filtered.size - 1).coerceAtLeast(0)) / 40
    val pageIndex = index.coerceIn(0, last)
    if (chosen != null) {
        scroll(className = "page-scroll", key = "detail") {
            button(className = "secondary back", onClick = { selected = null; marketNotice = "" }) { +"‹ Back to upgrades" }
            div(className = "detail-card") {
                div(className = "detail-heading") {
                    item(SafeDriftClient.observed.icon(chosen.id(), props.page.section()), className = "large-icon", decorations = false)
                    div(className = "card-copy") {
                        div(className = "detail-title", style = rarity(chosen.rarity())) { +chosen.name() }
                        div(className = "muted") { +chosen.action() }
                    }
                }
                div(className = "metrics") {
                    metric("Cost", TrackerData.coins(chosen.cost()))
                    metric("Progress", chosen.progress().ifBlank { "—" })
                }
                if (!chosen.complete() && MarketAction.command(chosen.auctionId(), chosen.bazaarSearch()) != null) {
                    button(className = "primary", onClick = {
                        val mc = Minecraft.getInstance()
                        val cmd = MarketAction.command(chosen.auctionId(), chosen.bazaarSearch())
                        if (cmd != null && active() && mc.connection != null && account() == props.view.account) {
                            GuiLib.close()
                            mc.connection?.sendCommand(cmd)
                        } else marketNotice = "Join Hypixel to open this item."
                    }) { +"Open item in market" }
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
                onChange = { query = it.value; index = 0 })
            button(className = if (all) "secondary chosen" else "secondary", onClick = { all = !all; index = 0 }) {
                +(if (all) "All items" else "Missing")
            }
            button(className = "secondary", onClick = { sortName = !sortName; index = 0 }) { +(if (sortName) "Name" else "Plan") }
        }
        if (section.note().isNotBlank()) div(className = "muted small") { +section.note() }
        div(className = "table-head") {
            span(className = "row-main") { +"${filtered.size} upgrades" }
            span(className = "row-cost") { +"Coins" }
        }
        scroll(className = "row-list", key = "list:$pageIndex:$query:$all:$sortName") {
            if (filtered.isEmpty()) div(className = "empty") { +"No matching upgrades." }
            for ((i, row) in filtered.drop(pageIndex * 40).take(40).withIndex()) {
                button(className = "upgrade-row", key = "${row.id()}:${row.name()}:$i", onClick = {
                    selected = row.id() + ":" + row.name(); marketNotice = ""
                }) {
                    item(SafeDriftClient.observed.icon(row.id(), props.page.section()), className = "row-icon", decorations = false)
                    div(className = "row-main") {
                        div(className = "row-name", style = rarity(row.rarity())) { +row.name() }
                        div(className = "muted small") { +(row.action() + if (row.progress().isBlank()) "" else " · " + row.progress()) }
                    }
                    div(className = "row-cost") {
                        div(className = "coin") { +TrackerData.coins(row.cost()) }
                        div(className = "muted small") {
                            +(row.efficiency()?.let { TrackerData.coins(it) + "/MP" }
                                ?: row.cumulative()?.let { "Σ " + TrackerData.coins(it) } ?: "")
                        }
                    }
                    span(className = "arrow") { +"›" }
                }
            }
        }
        if (last > 0) div(className = "pager") {
            button(className = "secondary", disabled = pageIndex == 0, onClick = { index = pageIndex - 1 }) { +"Previous" }
            span(className = "muted") { +"${pageIndex + 1} / ${last + 1}" }
            button(className = "secondary", disabled = pageIndex == last, onClick = { index = pageIndex + 1 }) { +"Next" }
        }
    }
}
private fun rarity(value: String) = "color: #%06x;".format(Theme.rarity(value) and 0xffffff)

private val Settings = component<View>("Settings") { view ->
    val c = SafeDriftClient.config
    var sync by useState(c.automaticSync)
    var hud by useState(c.hud)
    var pos by useState(c.hudX to c.hudY)
    var notice by useState("")
    fun save() { notice = if (c.save()) "Preferences saved" else "Changed for this session; could not save." }
    fun move(dx: Int, dy: Int) {
        val w = Minecraft.getInstance().window
        c.hudX = (c.hudX + dx).coerceIn(0, (w.guiScaledWidth - 150).coerceAtLeast(0))
        c.hudY = (c.hudY + dy).coerceIn(0, (w.guiScaledHeight - 31).coerceAtLeast(0))
        pos = c.hudX to c.hudY; save()
    }
    scroll(className = "page-scroll") {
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
