package info.xcharlottex.playerclaims

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.scheduler.BukkitTask
import java.util.UUID
import kotlin.math.abs

/** Shows the edges of a claim with particles only that player sees, and says whose claim you walk into. */
internal class Outlines(private val plugin: PlayerClaims) : Listener {

    private companion object {
        const val NEAR = 40.0
        val WHITE = Particle.DustOptions(Color.WHITE, 1.2f)
    }

    private val showing = HashMap<UUID, BukkitTask>()

    fun show(player: Player, claim: Claim) = start(player) { dots(player, claim) }

    /** The first corner, before there's a claim to show. */
    fun corner(player: Player, x: Int, z: Int) = start(player) { pillar(player, x + 0.5, z + 0.5) }

    private fun start(player: Player, draw: () -> Unit) {
        stop(player.uniqueId)
        var times = plugin.settings().showSeconds() * 2
        val world = player.world
        showing[player.uniqueId] = Bukkit.getScheduler().runTaskTimer(plugin, Runnable {
            if (times-- <= 0 || !player.isOnline || player.world != world) stop(player.uniqueId) else draw()
        }, 0L, 10L)
    }

    private fun stop(id: UUID) {
        showing.remove(id)?.cancel()
    }

    private fun dots(player: Player, claim: Claim) {
        if (player.world.name != claim.world) return
        val area = claim.area
        // the outside edges of the blocks, not their middles
        val x1 = area.minX.toDouble()
        val z1 = area.minZ.toDouble()
        val x2 = area.maxX + 1.0
        val z2 = area.maxZ + 1.0
        val me = player.location
        // only the part near the player, so big claims don't send thousands
        var x = maxOf(x1, Math.floor(me.x - NEAR))
        while (x <= minOf(x2, me.x + NEAR)) {
            line(player, me, x, z1)
            line(player, me, x, z2)
            x += 1.0
        }
        var z = maxOf(z1, Math.floor(me.z - NEAR))
        while (z <= minOf(z2, me.z + NEAR)) {
            line(player, me, x1, z)
            line(player, me, x2, z)
            z += 1.0
        }
        for (px in listOf(x1, x2)) for (pz in listOf(z1, z2)) pillar(player, px, pz)
    }

    private fun line(player: Player, me: Location, x: Double, z: Double) {
        if (abs(x - me.x) > NEAR || abs(z - me.z) > NEAR) return
        dot(player, x, me.y + 0.3, z)
        dot(player, x, me.y + 1.5, z)
    }

    private fun pillar(player: Player, x: Double, z: Double) {
        val me = player.location
        if (abs(x - me.x) > NEAR || abs(z - me.z) > NEAR) return
        for (i in -4..8) dot(player, x, me.y + i * 0.75, z)
    }

    private fun dot(player: Player, x: Double, y: Double, z: Double) =
        player.spawnParticle(Particle.DUST, x, y, z, 1, 0.0, 0.0, 0.0, 0.0, WHITE)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onMove(event: PlayerMoveEvent) {
        if (event.hasChangedBlock()) entered(event.player, event.from, event.to)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onTeleport(event: PlayerTeleportEvent) = entered(event.player, event.from, event.to)

    private fun entered(player: Player, from: Location, to: Location) {
        if (!plugin.settings().enterMessages()) return
        val before = plugin.claimAt(from)
        val now = plugin.claimAt(to)
        if (before === now) return
        val key = if (now != null) "entered" else "left"
        val about = now ?: before ?: return
        player.sendActionBar(plugin.settings().message(key, unparsed("player", about.ownerName), unparsed("claim", about.name)))
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) = stop(event.player.uniqueId)
}
