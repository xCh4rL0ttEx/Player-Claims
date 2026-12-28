package info.xcharlottex.playerclaims

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.EquipmentSlot
import java.util.UUID

/** Making claims by picking two corners, and moving a corner to resize one. */
internal class Corners(private val plugin: PlayerClaims) : Listener {

    private class Picked(val world: String, val x: Int, val z: Int, val resizing: Claim?) {
        val at = System.currentTimeMillis()
    }

    private class Click(val block: Block, val at: Long)

    private companion object {
        const val REACH = 100
        const val FORGET_AFTER = 5 * 60 * 1000L
    }

    private val picked = HashMap<UUID, Picked>()
    private val clicks = HashMap<UUID, Click>()

    // first, so the tool doesn't make paths or open things
    @EventHandler(priority = EventPriority.LOWEST)
    fun onTool(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_BLOCK && event.action != Action.RIGHT_CLICK_AIR) return
        val player = event.player
        if (player.inventory.itemInMainHand.type != plugin.settings().tool()) return
        if (!player.hasPermission("claims.use")) return
        event.setUseInteractedBlock(Event.Result.DENY)
        event.setUseItemInHand(Event.Result.DENY)
        // the other hand gets a go too, so stop it placing a torch or something
        if (event.hand != EquipmentSlot.HAND) return
        val block = event.clickedBlock ?: player.getTargetBlockExact(REACH) ?: return say(player, "too-far")
        // holding the button down keeps clicking the same block
        val now = System.currentTimeMillis()
        val last = clicks.put(player.uniqueId, Click(block, now))
        if (last == null || last.block != block || now - last.at > 400) pick(player, block)
    }

    fun pick(player: Player, block: Block) {
        val world = block.world.name
        if (world in plugin.settings().disabledWorlds()) return say(player, "disabled-world")
        val first = picked[player.uniqueId]
        // too long ago, in another world, or the claim's gone
        if (first == null || first.world != world || System.currentTimeMillis() - first.at > FORGET_AFTER ||
             (first.resizing != null && !plugin.claims().contains(first.resizing))) {
            return first(player, block, world)
        }
        val old = first.resizing
        val area = old?.area?.moveCorner(first.x, first.z, block.x, block.z) ?: Area.between(first.x, first.z, block.x, block.z)
        // keep the first corner if it didn't work, so only the second needs picking again
        if (make(player, world, area, old)) picked.remove(player.uniqueId)
    }

    private fun first(player: Player, block: Block, world: String) {
        val here = plugin.claimAt(block)
        if (here != null && !plugin.canManage(player, here)) return say(player, "taken", unparsed("player", here.ownerName))
        if (here != null && !here.area.isCorner(block.x, block.z)) {
            plugin.outlines().show(player, here)
            return say(player, "already-yours", unparsed("claim", here.name), unparsed("size", here.area.size()))
        }
        picked[player.uniqueId] = Picked(world, block.x, block.z, here)
        plugin.outlines().corner(player, block.x, block.z)
        say(player, if (here == null) "first-corner" else "moving-corner", unparsed("claim", here?.name ?: ""))
    }

    fun around(player: Player, size: Int) {
        val at = player.location
        if (at.world.name in plugin.settings().disabledWorlds()) return say(player, "disabled-world")
        make(player, at.world.name, Area.around(at.blockX, at.blockZ, size), null)
    }

    fun couldClaimAround(player: Player): Boolean {
        val at = player.location
        if (at.world.name in plugin.settings().disabledWorlds()) return false
        return problem(player, player.uniqueId, at.world.name, Area.around(at.blockX, at.blockZ, plugin.settings().aroundSize()), null) == null
    }

    private fun problem(player: Player, owner: UUID, world: String, area: Area, resizing: Claim?): ClaimRules.Problem? {
        // staff resizing someone else's claim aren't held to that player's limits
        val forOther = owner != player.uniqueId
        return ClaimRules.check(plugin.claims(), resizing, owner, world, area, plugin.settings().minSize(),
            if (forOther) Long.MAX_VALUE else plugin.maxClaims(player), if (forOther) Long.MAX_VALUE else plugin.maxBlocks(player))
    }

    private fun make(player: Player, world: String, area: Area, resizing: Claim?): Boolean {
        val claims = plugin.claims()
        val owner = resizing?.owner ?: player.uniqueId
        val problem = problem(player, owner, world, area, resizing)
        if (problem != null) {
            explain(player, problem, owner, world, area, resizing)
            return false
        }
        val claim = resizing ?: Claim(claims.nextId(), owner, player.name, world, ClaimRules.freeName(claims, owner), area)
            .also {
                it.flags.addAll(plugin.settings().newClaims())
                it.team = plugin.settings().newTeam()
            }
        if (resizing == null) claims.add(claim) else claims.resize(claim, area)
        plugin.save()
        plugin.outlines().show(player, claim)
        say(player, if (resizing == null) "claimed" else "resized", unparsed("claim", claim.name), unparsed("size", area.size()),
            unparsed("left", blocksLeft(player)))
        return true
    }

    private fun explain(player: Player, problem: ClaimRules.Problem, owner: UUID, world: String, area: Area, resizing: Claim?) {
        val settings = plugin.settings()
        when (problem) {
            ClaimRules.Problem.TOO_SMALL -> say(player, "too-small", unparsed("size", area.size()), unparsed("min", settings.minSize().toString()))
            ClaimRules.Problem.TOO_BIG -> say(player, "too-big", unparsed("size", area.size()), unparsed("max", ClaimRules.LONGEST.toString()))
            ClaimRules.Problem.TOO_MANY -> say(player, "too-many", unparsed("max", plugin.maxClaims(player).toString()))
            ClaimRules.Problem.NOT_ENOUGH_BLOCKS -> {
                val before = resizing?.area?.blocks() ?: 0
                val left = plugin.maxBlocks(player) - plugin.claims().blocksUsed(owner) + before
                say(player, "not-enough-blocks", unparsed("size", area.size()), unparsed("blocks", area.blocks().toString()),
                    unparsed("left", maxOf(0, left).toString()))
            }
            ClaimRules.Problem.OVERLAPS -> {
                val other = plugin.claims().overlapping(world, area, resizing)
                say(player, "overlaps", unparsed("player", other.ownerName))
                plugin.outlines().show(player, other)
            }
        }
    }

    fun blocksLeft(player: Player): String {
        val max = plugin.maxBlocks(player)
        return if (max == Long.MAX_VALUE) "unlimited" else maxOf(0, max - plugin.claims().blocksUsed(player.uniqueId)).toString()
    }

    fun cancel(player: Player) = picked.remove(player.uniqueId) != null

    private fun say(player: Player, key: String, vararg tags: TagResolver) = plugin.tell(player, plugin.settings().message(key, *tags))

    @EventHandler
    fun onWorld(event: PlayerChangedWorldEvent) {
        picked.remove(event.player.uniqueId)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        clicks.remove(event.player.uniqueId)
        picked.remove(event.player.uniqueId)
    }
}
