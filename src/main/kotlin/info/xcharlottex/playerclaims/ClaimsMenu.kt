package info.xcharlottex.playerclaims

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta
import java.util.UUID

/** A chest menu where each slot can do something when it's clicked. */
internal abstract class Menu(protected val plugin: PlayerClaims, protected val viewer: Player, rows: Int, title: Component) : InventoryHolder {

    private val chest: Inventory = Bukkit.createInventory(this, rows * 9, title)
    private val clicks = HashMap<Int, () -> Unit>()

    override fun getInventory() = chest

    protected abstract fun fill()

    fun open() {
        refresh()
        viewer.openInventory(chest)
    }

    protected fun refresh() {
        chest.clear()
        clicks.clear()
        val pane = ItemStack(Material.GRAY_STAINED_GLASS_PANE).apply { editMeta { it.isHideTooltip = true } }
        for (slot in chest.size - 9 until chest.size) chest.setItem(slot, pane)
        fill()
    }

    protected fun put(slot: Int, item: ItemStack, click: (() -> Unit)? = null) {
        chest.setItem(slot, item)
        if (click != null) clicks[slot] = click
    }

    fun click(slot: Int) {
        clicks[slot]?.invoke()
    }

    protected fun line(text: String, colour: NamedTextColor = NamedTextColor.GRAY) = text(text, colour)

    protected fun item(material: Material, name: String, vararg lore: Component): ItemStack {
        val item = ItemStack(material)
        item.editMeta { meta ->
            meta.displayName(text(name, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false))
            meta.lore(lore.map { it.decoration(TextDecoration.ITALIC, false) })
        }
        return item
    }

    protected fun head(id: UUID, name: String, vararg lore: Component): ItemStack {
        val item = item(Material.PLAYER_HEAD, name, *lore)
        item.editMeta(SkullMeta::class.java) { it.playerProfile = Bukkit.createProfile(id, name) }
        return item
    }
}

/** Everyone's claims, for /claims. */
internal class ClaimsMenu(plugin: PlayerClaims, viewer: Player, private val owner: UUID, private val ownerName: String) :
    Menu(plugin, viewer, minOf(6, (plugin.claims().of(owner).size + 8) / 9 + 1).coerceAtLeast(2), plugin.settings().menuTitle()) {

    override fun fill() {
        val claims = plugin.claims().of(owner)
        claims.take(inventory.size - 9).forEachIndexed { slot, claim ->
            put(slot, icon(claim)) { ClaimMenu(plugin, viewer, claim).open() }
        }
        val mine = owner == viewer.uniqueId
        val about = mutableListOf<Component>(line("Claims: ${claims.size}"), line("Blocks used: ${plugin.claims().blocksUsed(owner)}"))
        if (mine) {
            about += line("Blocks left: ${plugin.corners().blocksLeft(viewer)}")
            about += line("Right-click two corners with a ${plugin.settings().tool().key.key.replace('_', ' ')}", NamedTextColor.DARK_GRAY)
        }
        put(inventory.size - 5, item(Material.BOOK, if (mine) "Your claims" else "$ownerName's claims", *about.toTypedArray()))
    }

    private fun icon(claim: Claim): ItemStack {
        val material = when (Bukkit.getWorld(claim.world)?.environment) {
            World.Environment.NETHER -> Material.NETHERRACK
            World.Environment.THE_END -> Material.END_STONE
            null -> Material.BARRIER
            else -> Material.GRASS_BLOCK
        }
        val home = HomesLink.homeIn(plugin, claim)
        return item(material, claim.name,
            line("${claim.area.size()} at ${claim.area.minX}, ${claim.area.minZ} in ${claim.world}"),
            line("Trusted players: ${claim.friends.size}"),
            if (home != null) line("Home: $home") else Component.empty(),
            line("Click to change it", NamedTextColor.GREEN))
    }
}

/** One claim: who's trusted, what's allowed, and removing it. */
internal class ClaimMenu(plugin: PlayerClaims, viewer: Player, private val claim: Claim) : Menu(plugin, viewer, 5, text(claim.name)) {

    private companion object {
        const val FRIENDS = 18
        const val MOST_FRIENDS = 18
    }

    private var confirming: Any? = null

    override fun fill() {
        val home = HomesLink.homeIn(plugin, claim)
        put(4, item(Material.FILLED_MAP, claim.name, line("Owner: ${claim.ownerName}"), line("Size: ${claim.area.size()}"),
            line("Corner: ${claim.area.minX}, ${claim.area.minZ} in ${claim.world}")))

        Flag.entries.forEachIndexed { i, flag ->
            val on = claim.on(flag)
            put(if (i < 3) 10 + i else 11 + i, item(icon(flag), flag.title, line(flag.about),
                line(if (on) "On" else "Off", if (on) NamedTextColor.GREEN else NamedTextColor.RED),
                line("Click to turn ${if (on) "off" else "on"}", NamedTextColor.DARK_GRAY))) {
                change { claim.toggle(flag) }
            }
        }

        if (plugin.teams().installed()) {
            val team = claim.team
            val next = if (team == null) Trust.USE else Trust.entries.getOrNull(team.ordinal + 1)
            put(13, item(Material.WHITE_BANNER, "Team", line("Your team can use ${team?.about ?: "nothing here"}"),
                line("Click for ${next?.about ?: "nothing"}", NamedTextColor.DARK_GRAY))) {
                change { claim.team = next }
            }
        }

        if (claim.friends.isEmpty()) {
            put(FRIENDS + 4, item(Material.PLAYER_HEAD, "Nobody trusted yet", line("Stand in the claim and type"),
                line("/claim trust <player> [use|work|chests|build]", NamedTextColor.DARK_GRAY)))
        }
        claim.friends.entries.take(MOST_FRIENDS).forEachIndexed { i, (id, friend) ->
            val sure = confirming == id
            put(FRIENDS + i, head(id, friend.name(), line("Can use ${friend.trust().about}"),
                line(if (sure) "Click again to remove them" else "Click to remove", if (sure) NamedTextColor.RED else NamedTextColor.DARK_GRAY))) {
                if (sure) change { claim.friends.remove(id) } else ask(id)
            }
        }

        val bottom = inventory.size - 9
        put(bottom, item(Material.ARROW, "Back")) { ClaimsMenu(plugin, viewer, claim.owner, claim.ownerName).open() }
        put(bottom + 3, item(Material.GLOWSTONE_DUST, "Show the edges", line("You need to be near it"))) {
            viewer.closeInventory()
            plugin.outlines().show(viewer, claim)
        }
        if (home != null && claim.owner == viewer.uniqueId) {
            put(bottom + 5, item(Material.ENDER_PEARL, "Go home", line("Teleport to $home"))) {
                viewer.closeInventory()
                viewer.performCommand("playerhomes:home $home")
            }
        }
        val sure = confirming == claim
        put(bottom + 8, item(if (sure) Material.TNT else Material.BARRIER, "Remove this claim",
            line(if (sure) "Click again to remove it" else "Click to remove", if (sure) NamedTextColor.RED else NamedTextColor.DARK_GRAY))) {
            if (sure) remove() else ask(claim)
        }
    }

    private fun icon(flag: Flag) = when (flag) {
        Flag.PVP -> Material.IRON_SWORD
        Flag.EXPLOSIONS -> Material.TNT
        Flag.FIRE -> Material.FLINT_AND_STEEL
        Flag.MOB_DAMAGE -> Material.ENDER_PEARL
        Flag.MONSTERS -> Material.ZOMBIE_HEAD
        Flag.VISITORS -> Material.OAK_DOOR
    }

    private fun ask(about: Any) {
        confirming = about
        refresh()
    }

    // it could have been removed or handed back while the menu was open
    private fun allowed(): Boolean {
        val fine = plugin.claims().contains(claim) && (claim.owner == viewer.uniqueId || viewer.hasPermission("claims.admin"))
        if (!fine) viewer.closeInventory()
        return fine
    }

    private fun change(edit: () -> Unit) {
        if (!allowed()) return
        confirming = null
        edit()
        plugin.save()
        refresh()
    }

    private fun remove() {
        if (!allowed()) return
        plugin.claims().remove(claim)
        plugin.save()
        plugin.tell(viewer, plugin.settings().message("removed", unparsed("claim", claim.name)))
        ClaimsMenu(plugin, viewer, claim.owner, claim.ownerName).open()
    }
}

/** Stops items being taken from menus and passes clicks on. */
internal class MenuListener : Listener {

    @EventHandler
    fun onClick(event: InventoryClickEvent) {
        val menu = event.inventory.getHolder(false) as? Menu ?: return
        event.isCancelled = true
        if (event.rawSlot in 0 until event.inventory.size) menu.click(event.rawSlot)
    }

    @EventHandler
    fun onDrag(event: InventoryDragEvent) {
        if (event.inventory.getHolder(false) is Menu) event.isCancelled = true
    }
}
