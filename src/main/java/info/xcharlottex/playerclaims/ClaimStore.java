package info.xcharlottex.playerclaims;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Saves claims to claims.yml, and keeps the save before it as a backup. */
final class ClaimStore {

    private final Path file;
    private final Path backup;
    private final Logger log;

    ClaimStore(File folder, Logger log) {
        this.file = folder.toPath().resolve("claims.yml");
        this.backup = folder.toPath().resolve("claims-backup.yml");
        this.log = log;
    }

    /**
     * False if there are claims but they couldn't be read, so nothing should be saved over them.
     * Claims from before 0.2.0 get newTeam for their team.
     */
    boolean load(ClaimMap claims, Trust newTeam) {
        claims.clear();
        if (!Files.exists(file) && !Files.exists(backup)) return true;
        if (read(file, claims, newTeam)) return true;
        log.warning("Couldn't read claims.yml, trying claims-backup.yml");
        if (!read(backup, claims, newTeam)) return false;
        // out of the way, so it doesn't replace the good backup
        if (Files.exists(file)) {
            try {
                Files.move(file, file.resolveSibling("claims-broken.yml"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                log.log(Level.WARNING, "Couldn't move the broken claims.yml", e);
            }
        }
        log.warning("Loaded " + claims.all().size() + " claims from the backup.");
        return true;
    }

    private boolean read(Path from, ClaimMap claims, Trust newTeam) {
        if (!Files.exists(from)) return false;
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(from.toFile());
        } catch (IOException | InvalidConfigurationException e) {
            log.log(Level.SEVERE, "Couldn't read " + from.getFileName(), e);
            return false;
        }
        ConfigurationSection all = yaml.getConfigurationSection("claims");
        // a file that got cut off or emptied has no claims section
        if (all == null) return false;
        claims.clear();
        for (String key : all.getKeys(false)) {
            ConfigurationSection s = all.getConfigurationSection(key);
            if (s == null) continue;
            try {
                claims.add(readClaim(Integer.parseInt(key), s, newTeam));
            } catch (IllegalArgumentException | NullPointerException e) {
                log.warning("Skipped claim " + key + ", it's missing something: " + e.getMessage());
            }
        }
        return true;
    }

    private static Claim readClaim(int id, ConfigurationSection s, Trust newTeam) {
        Claim claim = new Claim(id, UUID.fromString(s.getString("owner")), s.getString("owner-name", "Unknown"),
                s.getString("world"), s.getString("name", "claim-" + id),
                Area.between(s.getInt("x1"), s.getInt("z1"), s.getInt("x2"), s.getInt("z2")));
        claim.team = s.contains("team") ? Trust.read(s.getString("team")) : newTeam;
        for (Flag flag : Flag.values()) {
            if (s.getBoolean("allow." + flag.key())) claim.flags.add(flag);
        }
        ConfigurationSection friends = s.getConfigurationSection("trusted");
        if (friends == null) return claim;
        for (String friend : friends.getKeys(false)) {
            Trust trust = Trust.read(friends.getString(friend + ".can"));
            if (trust != null) {
                claim.friends.put(UUID.fromString(friend), new Claim.Friend(friends.getString(friend + ".name", "Unknown"), trust));
            }
        }
        return claim;
    }

    void save(ClaimMap claims) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.createSection("claims");
        for (Claim claim : claims.all()) {
            ConfigurationSection s = yaml.createSection("claims." + claim.id);
            s.set("owner", claim.owner.toString());
            s.set("owner-name", claim.ownerName);
            s.set("name", claim.name);
            s.set("world", claim.world);
            s.set("x1", claim.area.minX());
            s.set("z1", claim.area.minZ());
            s.set("x2", claim.area.maxX());
            s.set("z2", claim.area.maxZ());
            s.set("team", claim.team == null ? "none" : claim.team.key());
            for (Flag flag : Flag.values()) s.set("allow." + flag.key(), claim.on(flag));
            claim.friends.forEach((id, friend) -> {
                s.set("trusted." + id + ".name", friend.name());
                s.set("trusted." + id + ".can", friend.trust().key());
            });
        }
        // write it next to the old one first, so a crash halfway can't lose everything
        Path fresh = file.resolveSibling("claims-new.yml");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(fresh, yaml.saveToString());
            if (Files.exists(file)) Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
            Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.log(Level.SEVERE, "Couldn't save claims.yml", e);
        }
    }
}
