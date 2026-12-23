package info.xcharlottex.playerclaims;

import org.bukkit.Location;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.UUID;

/** Asks Player Homes about homes, if it's installed. Neither plugin needs the other to run. */
final class HomesLink {

    private HomesLink() {
    }

    /** The name of the owner's first home in a claim, or null. */
    static String homeIn(JavaPlugin plugin, Claim claim) {
        Plugin homes = plugin.getServer().getPluginManager().getPlugin("PlayerHomes");
        if (homes == null || !homes.isEnabled()) return null;
        try {
            Map<?, ?> all = (Map<?, ?>) homes.getClass().getMethod("homesOf", UUID.class).invoke(homes, claim.owner);
            for (Map.Entry<?, ?> home : all.entrySet()) {
                Location at = (Location) home.getValue();
                if (at.getWorld() != null && at.getWorld().getName().equals(claim.world)
                        && claim.area.contains(at.getBlockX(), at.getBlockZ())) return (String) home.getKey();
            }
        } catch (ReflectiveOperationException | ClassCastException e) {
            // Player Homes before 0.2.0 doesn't have it
            return null;
        }
        return null;
    }
}
