package info.xcharlottex.playerclaims;

import org.bukkit.Material;

import java.util.Locale;

/** Things the owner can turn on or off for a claim. */
enum Flag {
    PVP(Material.IRON_SWORD, "PvP", "Players can hurt each other here"),
    EXPLOSIONS(Material.TNT, "Explosions", "Creepers and TNT can break things"),
    FIRE(Material.FLINT_AND_STEEL, "Fire spread", "Fire can spread and burn blocks"),
    MOB_DAMAGE(Material.ENDER_PEARL, "Mob damage", "Endermen and other mobs can change blocks"),
    MONSTERS(Material.ZOMBIE_HEAD, "Monsters", "Monsters can spawn here"),
    VISITORS(Material.OAK_DOOR, "Visitors", "Anyone can use doors and buttons");

    final Material icon;
    final String title;
    final String about;

    Flag(Material icon, String title, String about) {
        this.icon = icon;
        this.title = title;
        this.about = about;
    }

    /** How it's written in the config, like mob-damage. */
    String key() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
