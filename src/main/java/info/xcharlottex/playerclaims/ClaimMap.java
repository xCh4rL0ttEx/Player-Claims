package info.xcharlottex.playerclaims;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Every claim, sorted by chunk so finding the one at a block is quick. */
final class ClaimMap {

    private final Map<Integer, Claim> claims = new LinkedHashMap<>();
    private final Map<String, Map<Long, List<Claim>>> chunks = new HashMap<>();
    private int nextId = 1;

    /** Null if nobody has claimed it. */
    Claim at(String world, int x, int z) {
        Map<Long, List<Claim>> there = chunks.get(world);
        if (there == null) return null;
        List<Claim> near = there.get(chunk(x >> 4, z >> 4));
        if (near == null) return null;
        for (Claim claim : near) {
            if (claim.area.contains(x, z)) return claim;
        }
        return null;
    }

    /** The first claim in the way, or null. */
    Claim overlapping(String world, Area area, Claim ignore) {
        for (Claim claim : claims.values()) {
            if (claim != ignore && claim.world.equals(world) && claim.area.overlaps(area)) return claim;
        }
        return null;
    }

    List<Claim> of(UUID owner) {
        List<Claim> mine = new ArrayList<>();
        for (Claim claim : claims.values()) {
            if (claim.owner.equals(owner)) mine.add(claim);
        }
        return mine;
    }

    Claim named(UUID owner, String name) {
        for (Claim claim : of(owner)) {
            if (claim.name.equalsIgnoreCase(name)) return claim;
        }
        return null;
    }

    UUID ownerNamed(String name) {
        for (Claim claim : claims.values()) {
            if (claim.ownerName.equalsIgnoreCase(name)) return claim.owner;
        }
        return null;
    }

    long blocksUsed(UUID owner) {
        return of(owner).stream().mapToLong(claim -> claim.area.blocks()).sum();
    }

    Collection<Claim> all() {
        return claims.values();
    }

    boolean contains(Claim claim) {
        return claims.get(claim.id) == claim;
    }

    int nextId() {
        return nextId;
    }

    void add(Claim claim) {
        claims.put(claim.id, claim);
        nextId = Math.max(nextId, claim.id + 1);
        index(claim);
    }

    void remove(Claim claim) {
        claims.remove(claim.id);
        unindex(claim);
    }

    void resize(Claim claim, Area area) {
        unindex(claim);
        claim.area = area;
        index(claim);
    }

    void clear() {
        claims.clear();
        chunks.clear();
        nextId = 1;
    }

    private void index(Claim claim) {
        Map<Long, List<Claim>> there = chunks.computeIfAbsent(claim.world, k -> new HashMap<>());
        for (int x = claim.area.minX() >> 4; x <= claim.area.maxX() >> 4; x++) {
            for (int z = claim.area.minZ() >> 4; z <= claim.area.maxZ() >> 4; z++) {
                there.computeIfAbsent(chunk(x, z), k -> new ArrayList<>(1)).add(claim);
            }
        }
    }

    private void unindex(Claim claim) {
        Map<Long, List<Claim>> there = chunks.get(claim.world);
        if (there == null) return;
        for (int x = claim.area.minX() >> 4; x <= claim.area.maxX() >> 4; x++) {
            for (int z = claim.area.minZ() >> 4; z <= claim.area.maxZ() >> 4; z++) {
                List<Claim> near = there.get(chunk(x, z));
                if (near == null) continue;
                near.remove(claim);
                if (near.isEmpty()) there.remove(chunk(x, z));
            }
        }
    }

    private static long chunk(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }
}
