package info.xcharlottex.playerclaims

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.command.TabExecutor
import org.bukkit.entity.Player
import java.util.UUID

/** /claim, /claims and /unclaim. */
internal class ClaimCommands(private val plugin: PlayerClaims) : TabExecutor {

    private companion object {
        val PARTS = listOf("corner", "around", "cancel", "trust", "untrust", "team", "name", "show", "home", "help")
    }

    // so /unclaim has to be typed twice
    private val removing = HashMap<UUID, Pair<Claim, Long>>()

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        val name = command.name.lowercase()
        if (name == "claims" && args.firstOrNull()?.lowercase() == "reload" && sender.hasPermission("claims.admin")) {
            plugin.load()
            say(sender, "reloaded")
            return true
        }
        if (sender !is Player) {
            say(sender, "players-only")
            return true
        }
        when (name) {
            "claims" -> claims(sender, args.firstOrNull())
            "unclaim" -> unclaim(sender)
            "claim" -> claim(sender, args.firstOrNull()?.lowercase(), args.drop(1))
        }
        return true
    }

    private fun claim(player: Player, part: String?, rest: List<String>) {
        when (part) {
            null -> info(player)
            "corner" -> plugin.corners().pick(player, player.location.block)
            "around" -> around(player, rest.firstOrNull())
            "cancel" -> say(player, if (plugin.corners().cancel(player)) "cancelled" else "nothing-to-cancel")
            "trust" -> trust(player, rest)
            "untrust" -> untrust(player, rest.firstOrNull())
            "team" -> team(player, rest.firstOrNull())
            "name" -> rename(player, rest.firstOrNull())
            "show" -> here(player)?.let { plugin.outlines().show(player, it) }
            "home" -> home(player, rest.firstOrNull())
            "bypass" -> if (player.hasPermission("claims.admin")) say(player, if (plugin.toggleBypass(player)) "bypass-on" else "bypass-off") else help(player)
            else -> help(player)
        }
    }

    private fun help(player: Player) = say(player, "help", unparsed("tool", toolName()))

    private fun toolName() = plugin.settings().tool().key.key.replace('_', ' ')

    /** The claim you're in, or says there isn't one. */
    private fun here(player: Player): Claim? {
        val claim = plugin.claimAt(player.location)
        if (claim == null) say(player, "not-claimed")
        return claim
    }

    /** The same, but it has to be yours. */
    private fun mine(player: Player): Claim? {
        val claim = here(player) ?: return null
        if (plugin.canManage(player, claim)) return claim
        say(player, "not-yours", unparsed("player", claim.ownerName))
        return null
    }

    private fun info(player: Player) {
        val claim = plugin.claimAt(player.location)
            ?: return say(player, "start", unparsed("tool", toolName()), unparsed("left", plugin.corners().blocksLeft(player)))
        say(player, "info", unparsed("claim", claim.name), unparsed("player", claim.ownerName), unparsed("size", claim.area.size()))
        plugin.outlines().show(player, claim)
    }

    private fun around(player: Player, size: String?) {
        val wide = if (size == null) plugin.settings().aroundSize() else size.toIntOrNull()?.takeIf { it > 0 } ?: return help(player)
        plugin.corners().around(player, wide)
    }

    private fun trust(player: Player, rest: List<String>) {
        val claim = mine(player) ?: return
        val name = rest.firstOrNull() ?: return say(player, "trust-help")
        val trust = if (rest.size < 2) Trust.BUILD else Trust.read(rest[1]) ?: return say(player, "trust-help")
        val other = Bukkit.getPlayerExact(name) ?: Bukkit.getOfflinePlayerIfCached(name)
            ?: return say(player, "no-player", unparsed("player", name))
        if (other.uniqueId == claim.owner) return say(player, "trust-owner")
        claim.friends[other.uniqueId] = Claim.Friend(other.name ?: name, trust)
        plugin.save()
        say(player, "trusted", unparsed("player", other.name ?: name), unparsed("trust", trust.about), unparsed("claim", claim.name))
    }

    private fun untrust(player: Player, name: String?) {
        val claim = mine(player) ?: return
        if (name == null) return say(player, "trust-help")
        val id = claim.friends.entries.firstOrNull { it.value.name().equals(name, ignoreCase = true) }?.key
            ?: return say(player, "not-trusted", unparsed("player", name))
        val gone = claim.friends.remove(id)
        plugin.save()
        say(player, "untrusted", unparsed("player", gone?.name() ?: name), unparsed("claim", claim.name))
    }

    private fun team(player: Player, can: String?) {
        val claim = mine(player) ?: return
        val trust = Trust.read(can)
        if (trust == null && !can.equals("none", ignoreCase = true)) return say(player, "team-help")
        claim.team = trust
        plugin.save()
        say(player, "team-trusted", unparsed("trust", trust?.about ?: "nothing"), unparsed("claim", claim.name))
    }

    private fun rename(player: Player, name: String?) {
        val claim = mine(player) ?: return
        if (!ClaimRules.validName(name)) return say(player, "bad-name")
        val other = plugin.claims().named(claim.owner, name)
        if (other != null && other !== claim) return say(player, "name-used", unparsed("claim", other.name))
        claim.name = name
        plugin.save()
        say(player, "renamed", unparsed("claim", claim.name))
    }

    private fun home(player: Player, name: String?) {
        val mine = plugin.claims().of(player.uniqueId)
        if (mine.isEmpty()) return say(player, "no-claims", unparsed("tool", toolName()))
        val look = if (name == null) mine else listOf(plugin.claims().named(player.uniqueId, name)
            ?: return say(player, "no-claim", unparsed("claim", name)))
        val home = look.firstNotNullOfOrNull { HomesLink.homeIn(plugin, it) } ?: return say(player, "no-home")
        // through the command, so its wait and cost still count
        player.performCommand("playerhomes:home $home")
    }

    private fun unclaim(player: Player) {
        val claim = mine(player) ?: return
        val asked = removing.remove(player.uniqueId)
        if (asked == null || asked.first !== claim || System.currentTimeMillis() - asked.second > 15_000) {
            removing[player.uniqueId] = claim to System.currentTimeMillis()
            plugin.outlines().show(player, claim)
            return say(player, "confirm-remove", unparsed("claim", claim.name), unparsed("size", claim.area.size()))
        }
        plugin.claims().remove(claim)
        plugin.save()
        say(player, "removed", unparsed("claim", claim.name))
    }

    private fun claims(player: Player, other: String?) {
        if (other == null || !player.hasPermission("claims.admin")) return ClaimsMenu(plugin, player, player.uniqueId, player.name).open()
        val id = Bukkit.getPlayerExact(other)?.uniqueId ?: plugin.claims().ownerNamed(other)
            ?: return say(player, "no-player", unparsed("player", other))
        ClaimsMenu(plugin, player, id, other).open()
    }

    private fun say(to: CommandSender, key: String, vararg tags: TagResolver) {
        plugin.tell(to, plugin.settings().message(key, *tags))
    }

    override fun onTabComplete(sender: CommandSender, command: Command, label: String, args: Array<out String>): List<String> {
        if (sender !is Player) return emptyList()
        val admin = sender.hasPermission("claims.admin")
        val players = { Bukkit.getOnlinePlayers().filter { sender.canSee(it) }.map { it.name } }
        val options = when (command.name.lowercase()) {
            "claims" -> if (args.size == 1 && admin) players() + "reload" else emptyList()
            "claim" -> when {
                args.size == 1 -> if (admin) PARTS + "bypass" else PARTS
                args.size == 2 && args[0].equals("trust", true) -> players() - sender.name
                args.size == 2 && args[0].equals("untrust", true) -> plugin.claimAt(sender.location)
                    ?.takeIf { plugin.canManage(sender, it) }?.friends?.values?.map { it.name() } ?: emptyList()
                args.size == 2 && args[0].equals("team", true) -> Trust.entries.map { it.key() } + "none"
                args.size == 2 && args[0].equals("home", true) -> plugin.claims().of(sender.uniqueId).map { it.name }
                args.size == 3 && args[0].equals("trust", true) -> Trust.entries.map { it.key() }
                else -> emptyList()
            }
            else -> emptyList()
        }
        return options.filter { it.startsWith(args.last(), ignoreCase = true) }
    }
}
