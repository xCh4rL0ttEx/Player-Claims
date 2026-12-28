package info.xcharlottex.playerclaims;

import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.Method;
import java.util.UUID;

/** Asks Player Teams who's in a team together, if it's installed. Neither plugin needs the other to run. */
final class TeamsLink {

    private final JavaPlugin plugin;
    // kept, because this gets asked a lot
    private Plugin teams;
    private Method together;

    TeamsLink(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    boolean installed() {
        Plugin found = plugin.getServer().getPluginManager().getPlugin("PlayerTeams");
        return found != null && found.isEnabled();
    }

    boolean together(UUID one, UUID two) {
        Plugin found = plugin.getServer().getPluginManager().getPlugin("PlayerTeams");
        if (found == null || !found.isEnabled()) return false;
        try {
            if (found != teams) {
                together = found.getClass().getMethod("together", UUID.class, UUID.class);
                teams = found;
            }
            return (boolean) together.invoke(found, one, two);
        } catch (ReflectiveOperationException e) {
            plugin.getLogger().warning("Couldn't ask Player Teams about teams: " + e);
            return false;
        }
    }
}
