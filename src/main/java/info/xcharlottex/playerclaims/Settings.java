package info.xcharlottex.playerclaims;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Everything read from config.yml. */
record Settings(
        Material tool,
        int maxClaims,
        long maxBlocks,
        int minSize,
        int aroundSize,
        int showSeconds,
        boolean enterMessages,
        Set<Flag> newClaims,
        Trust newTeam,
        List<String> disabledWorlds,
        Component prefix,
        Component menuTitle,
        FileConfiguration config) {

    private static final MiniMessage MINI = MiniMessage.miniMessage();

    static Settings from(FileConfiguration config) {
        Material tool = Material.matchMaterial(config.getString("tool", "golden_shovel"));
        Set<Flag> flags = EnumSet.noneOf(Flag.class);
        for (Flag flag : Flag.values()) {
            if (config.getBoolean("new-claims." + flag.key())) flags.add(flag);
        }
        int minSize = Math.max(1, config.getInt("min-size", 5));
        return new Settings(
                tool == null || !tool.isItem() ? Material.GOLDEN_SHOVEL : tool,
                Math.max(0, config.getInt("max-claims", 5)),
                Math.max(0, config.getLong("max-blocks", 2500)),
                minSize,
                Math.max(minSize, config.getInt("around-size", 15)),
                Math.max(1, config.getInt("show-seconds", 15)),
                config.getBoolean("enter-messages", true),
                flags,
                Trust.read(config.getString("new-claims.team", "work")),
                config.getStringList("disabled-worlds"),
                MINI.deserialize(config.getString("prefix", "[Claims]")),
                MINI.deserialize(config.getString("menu-title", "Claims")),
                config);
    }

    Component message(String key, TagResolver... tags) {
        // no default here, so messages missing from an older config.yml come from the one in the jar
        String text = config.getString("messages." + key);
        return MINI.deserialize(text == null ? key : text, tags);
    }
}
