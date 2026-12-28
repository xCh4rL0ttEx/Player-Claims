package info.xcharlottex.playerclaims;

import java.util.Locale;

/** What someone can do in a claim. Each one includes the ones before it. */
enum Trust {
    USE("doors and buttons"),
    WORK("doors, crafting and furnaces"),
    CHESTS("doors, chests and animals"),
    BUILD("everything, including building");

    final String about;

    Trust(String about) {
        this.about = about;
    }

    String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Null if it isn't one of them. */
    static Trust read(String text) {
        for (Trust trust : values()) {
            if (trust.name().equalsIgnoreCase(text)) return trust;
        }
        return null;
    }
}
