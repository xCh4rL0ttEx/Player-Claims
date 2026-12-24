package info.xcharlottex.playerclaims;

import java.util.Locale;

/** Things the owner can turn on or off for a claim. */
enum Flag {
    PVP("PvP", "Players can hurt each other here"),
    EXPLOSIONS("Explosions", "Creepers and TNT can break things"),
    FIRE("Fire spread", "Fire can spread and burn blocks"),
    MOB_DAMAGE("Mob damage", "Endermen and other mobs can change blocks"),
    MONSTERS("Monsters", "Monsters can spawn here"),
    VISITORS("Visitors", "Anyone can use doors and buttons");

    final String title;
    final String about;

    Flag(String title, String about) {
        this.title = title;
        this.about = about;
    }

    /** How it's written in the config, like mob-damage. */
    String key() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
