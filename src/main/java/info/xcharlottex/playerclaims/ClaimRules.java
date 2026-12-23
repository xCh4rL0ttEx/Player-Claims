package info.xcharlottex.playerclaims;

import java.util.Collection;
import java.util.UUID;
import java.util.regex.Pattern;

/** Checks for new claims, kept apart so they can be tested. */
final class ClaimRules {

    /** Long enough for anyone, and stops a slip from claiming half the world. */
    static final int LONGEST = 2000;

    enum Problem { TOO_SMALL, TOO_BIG, TOO_MANY, NOT_ENOUGH_BLOCKS, OVERLAPS }

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]{1,16}");

    private ClaimRules() {
    }

    static boolean validName(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    /** What's wrong with a claim, or null if it's fine. Resizing is the claim being changed, or null for a new one. */
    static Problem check(ClaimMap claims, Claim resizing, UUID owner, String world, Area area,
                         int minSize, long maxClaims, long maxBlocks) {
        if (area.width() < minSize || area.length() < minSize) return Problem.TOO_SMALL;
        if (area.width() > LONGEST || area.length() > LONGEST) return Problem.TOO_BIG;
        if (resizing == null && claims.of(owner).size() >= maxClaims) return Problem.TOO_MANY;
        long others = claims.blocksUsed(owner) - (resizing == null ? 0 : resizing.area.blocks());
        // making one smaller is always fine, even if the limit has gone down since
        boolean bigger = resizing == null || area.blocks() > resizing.area.blocks();
        if (bigger && others + area.blocks() > maxBlocks) return Problem.NOT_ENOUGH_BLOCKS;
        if (claims.overlapping(world, area, resizing) != null) return Problem.OVERLAPS;
        return null;
    }

    /** The biggest number on the end of a permission, like claims.blocks.5000, or the default if that's bigger. */
    static long limit(Collection<String> permissions, String start, long fallback) {
        long best = fallback;
        for (String permission : permissions) {
            if (!permission.startsWith(start)) continue;
            try {
                best = Math.max(best, Long.parseLong(permission.substring(start.length())));
            } catch (NumberFormatException ignored) {
                // not a number, skip it
            }
        }
        return best;
    }

    /** The first free name, like claim-2. */
    static String freeName(ClaimMap claims, UUID owner) {
        int number = 1;
        while (claims.named(owner, "claim-" + number) != null) number++;
        return "claim-" + number;
    }
}
