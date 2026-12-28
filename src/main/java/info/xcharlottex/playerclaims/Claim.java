package info.xcharlottex.playerclaims;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Someone's land. The world is kept by name so it still loads if the world isn't there yet. */
final class Claim {

    /** Someone who's been trusted, with the name they had at the time. */
    record Friend(String name, Trust trust) {
    }

    final int id;
    final UUID owner;
    final String world;
    String ownerName;
    String name;
    Area area;
    // what the owner's team can do, or null for nothing
    Trust team;
    final Map<UUID, Friend> friends = new LinkedHashMap<>();
    final Set<Flag> flags = EnumSet.noneOf(Flag.class);

    Claim(int id, UUID owner, String ownerName, String world, String name, Area area) {
        this.id = id;
        this.owner = owner;
        this.ownerName = ownerName;
        this.world = world;
        this.name = name;
        this.area = area;
    }

    boolean allows(UUID player, Trust needed) {
        if (owner.equals(player)) return true;
        if (needed == Trust.USE && flags.contains(Flag.VISITORS)) return true;
        Friend friend = friends.get(player);
        return friend != null && friend.trust.compareTo(needed) >= 0;
    }

    /** What the owner's team can do here, once it's known they're in it. */
    boolean allowsTeam(Trust needed) {
        return team != null && team.compareTo(needed) >= 0;
    }

    boolean on(Flag flag) {
        return flags.contains(flag);
    }

    void toggle(Flag flag) {
        if (!flags.remove(flag)) flags.add(flag);
    }

    /** Whether something can move from one place into another, like water, pistons or hoppers. */
    static boolean canCross(Claim from, Claim to) {
        return to == null || from == to || (from != null && from.owner.equals(to.owner));
    }
}
