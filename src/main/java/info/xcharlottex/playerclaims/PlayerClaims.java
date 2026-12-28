package info.xcharlottex.playerclaims;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Lets players claim land by its corners and protects it. */
public final class PlayerClaims extends JavaPlugin implements Listener {

    private final ClaimMap claims = new ClaimMap();
    private final Set<UUID> bypassing = new HashSet<>();
    private final Map<UUID, Long> lastTold = new HashMap<>();
    private final TeamsLink teams = new TeamsLink(this);
    private Settings settings;
    private ClaimStore store;
    private Outlines outlines;
    private Corners corners;

    @Override
    public void onEnable() {
        load();
        store = new ClaimStore(getDataFolder(), getLogger());
        if (!store.load(claims, settings.newTeam())) {
            store = null;
            getLogger().severe("Your claims couldn't be read, so nothing is protected. The files haven't been changed.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        outlines = new Outlines(this);
        corners = new Corners(this);
        for (Listener listener : new Listener[]{this, new BlockGuard(this), new EntityGuard(this), corners, outlines, new MenuListener()}) {
            getServer().getPluginManager().registerEvents(listener, this);
        }
        ClaimCommands commands = new ClaimCommands(this);
        for (String name : new String[]{"claim", "claims", "unclaim"}) {
            PluginCommand command = getCommand(name);
            if (command != null) command.setExecutor(commands);
        }
    }

    @Override
    public void onDisable() {
        if (store != null) store.save(claims);
    }

    void load() {
        saveDefaultConfig();
        reloadConfig();
        settings = Settings.from(getConfig());
    }

    void save() {
        store.save(claims);
    }

    Settings settings() {
        return settings;
    }

    ClaimMap claims() {
        return claims;
    }

    Outlines outlines() {
        return outlines;
    }

    Corners corners() {
        return corners;
    }

    TeamsLink teams() {
        return teams;
    }

    Claim claimAt(Block block) {
        return claims.at(block.getWorld().getName(), block.getX(), block.getZ());
    }

    Claim claimAt(Location at) {
        return at.getWorld() == null ? null : claims.at(at.getWorld().getName(), at.getBlockX(), at.getBlockZ());
    }

    /** Whether a player can do something there. Nobody's land is always fine. */
    boolean can(Player player, Claim claim, Trust needed) {
        UUID id = player.getUniqueId();
        return claim == null || claim.allows(id, needed) || bypassing.contains(id)
                || (claim.allowsTeam(needed) && teams.together(claim.owner, id));
    }

    /** The same, but says whose claim it is if they can't. */
    boolean check(Player player, Claim claim, Trust needed) {
        if (can(player, claim, needed)) return true;
        long now = System.currentTimeMillis();
        Long last = lastTold.get(player.getUniqueId());
        if (last == null || now - last > 1000) {
            lastTold.put(player.getUniqueId(), now);
            player.sendActionBar(settings.message("protected", Placeholder.unparsed("player", claim.ownerName)));
        }
        return false;
    }

    /** Owners, and staff who have turned bypass on. */
    boolean canManage(Player player, Claim claim) {
        return claim.owner.equals(player.getUniqueId()) || bypassing.contains(player.getUniqueId());
    }

    boolean toggleBypass(Player player) {
        if (bypassing.remove(player.getUniqueId())) return false;
        return bypassing.add(player.getUniqueId());
    }

    long maxClaims(Player player) {
        return limit(player, "claims.limit.", settings.maxClaims());
    }

    long maxBlocks(Player player) {
        return limit(player, "claims.blocks.", settings.maxBlocks());
    }

    private long limit(Player player, String permission, long fallback) {
        if (player.hasPermission("claims.unlimited")) return Long.MAX_VALUE;
        List<String> has = player.getEffectivePermissions().stream()
                .filter(PermissionAttachmentInfo::getValue)
                .map(PermissionAttachmentInfo::getPermission)
                .toList();
        return ClaimRules.limit(has, permission, fallback);
    }

    void tell(CommandSender to, Component message) {
        to.sendMessage(Component.textOfChildren(settings.prefix(), Component.space(), message).colorIfAbsent(NamedTextColor.GRAY));
    }

    // names can change, so keep them up to date
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        for (Claim claim : claims.of(player.getUniqueId())) claim.ownerName = player.getName();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        bypassing.remove(event.getPlayer().getUniqueId());
        lastTold.remove(event.getPlayer().getUniqueId());
    }

    /** For Player Homes: whether someone can have a home there. */
    public boolean canHaveHome(Player player, Location at) {
        return can(player, claimAt(at), Trust.USE);
    }

    /** For Player Homes: whose claim it is, or null if it isn't claimed. */
    public String ownerAt(Location at) {
        Claim claim = claimAt(at);
        return claim == null ? null : claim.ownerName;
    }

    /** For Player Homes: whether they could claim the land where they're standing. */
    public boolean couldClaim(Player player) {
        return player.hasPermission("claims.use") && corners.couldClaimAround(player);
    }
}
