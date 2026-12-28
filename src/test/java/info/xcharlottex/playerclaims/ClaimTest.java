package info.xcharlottex.playerclaims;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ClaimTest {

    private static final UUID SAM = new UUID(0, 1);
    private static final UUID ALEX = new UUID(0, 2);

    private static Claim claim(int id, UUID owner, Area area) {
        return new Claim(id, owner, "Sam", "world", "claim-" + id, area);
    }

    private static ClaimRules.Problem check(ClaimMap claims, Claim resizing, Area area, long maxClaims, long maxBlocks) {
        return ClaimRules.check(claims, resizing, SAM, "world", area, 5, maxClaims, maxBlocks);
    }

    @Test
    void cornersWorkInAnyOrder() {
        Area area = new Area(-10, 5, 20, 30);
        assertEquals(area, Area.between(20, 5, -10, 30));
        assertEquals(area, Area.between(-10, 30, 20, 5));
        assertEquals("31 x 26", area.size());
        assertEquals(31 * 26, area.blocks());
    }

    @Test
    void farApartCornersDontOverflow() {
        Area area = Area.between(-30_000_000, -30_000_000, 30_000_000, 30_000_000);
        assertEquals(60_000_001L * 60_000_001L, area.blocks());
    }

    @Test
    void aroundIsTheSizeAskedFor() {
        for (int size : new int[]{1, 2, 15, 16}) {
            Area area = Area.around(-3, 7, size);
            assertEquals(size, area.width());
            assertEquals(size, area.length());
            assertTrue(area.contains(-3, 7));
        }
    }

    @Test
    void movingACornerKeepsTheOppositeOne() {
        Area area = new Area(0, 0, 10, 10);
        assertEquals(new Area(0, 0, 20, 15), area.moveCorner(10, 10, 20, 15));
        assertEquals(new Area(-5, 0, 10, 12), area.moveCorner(0, 10, -5, 12));
        // right past the other side
        assertEquals(new Area(10, 10, 30, 30), area.moveCorner(0, 0, 30, 30));
    }

    @Test
    void finds() {
        ClaimMap claims = new ClaimMap();
        Claim one = claim(1, SAM, new Area(-20, -20, 20, 20));
        Claim two = claim(2, ALEX, new Area(21, -20, 40, 20));
        claims.add(one);
        claims.add(two);
        assertSame(one, claims.at("world", 20, 20));
        assertSame(one, claims.at("world", -20, -20));
        assertSame(two, claims.at("world", 21, 0));
        assertNull(claims.at("world", 41, 0));
        assertNull(claims.at("world", -21, 0));
        assertNull(claims.at("world_nether", 0, 0));
        assertEquals(3, claims.nextId());

        claims.resize(one, new Area(-5, -5, 5, 5));
        assertNull(claims.at("world", 20, 20));
        assertSame(one, claims.at("world", 5, 5));
        claims.remove(one);
        assertNull(claims.at("world", 0, 0));
        assertFalse(claims.contains(one));
    }

    @Test
    void limits() {
        ClaimMap claims = new ClaimMap();
        Claim one = claim(1, SAM, new Area(0, 0, 9, 9));
        claims.add(one);
        claims.add(claim(2, ALEX, new Area(100, 0, 109, 9)));
        assertEquals(ClaimRules.Problem.TOO_SMALL, check(claims, null, new Area(20, 0, 23, 9), 5, 1000));
        assertEquals(ClaimRules.Problem.TOO_BIG, check(claims, null, new Area(20, 0, 2020, 9), 5, Long.MAX_VALUE));
        assertEquals(ClaimRules.Problem.TOO_MANY, check(claims, null, new Area(20, 0, 29, 9), 1, 1000));
        assertEquals(ClaimRules.Problem.NOT_ENOUGH_BLOCKS, check(claims, null, new Area(20, 0, 29, 9), 5, 199));
        assertNull(check(claims, null, new Area(20, 0, 29, 9), 5, 200));
        assertEquals(ClaimRules.Problem.OVERLAPS, check(claims, null, new Area(95, 0, 100, 9), 5, 1000));
        // next to each other is fine
        assertNull(check(claims, null, new Area(90, 0, 99, 9), 5, 1000));
    }

    @Test
    void resizing() {
        ClaimMap claims = new ClaimMap();
        Claim one = claim(1, SAM, new Area(0, 0, 19, 19));
        claims.add(one);
        claims.add(claim(2, ALEX, new Area(30, 0, 39, 9)));
        assertNull(check(claims, one, new Area(0, 0, 21, 19), 1, 500));
        assertEquals(ClaimRules.Problem.NOT_ENOUGH_BLOCKS, check(claims, one, new Area(0, 0, 21, 19), 1, 410));
        // smaller is fine even over the limit
        assertNull(check(claims, one, new Area(0, 0, 9, 19), 1, 50));
        assertEquals(ClaimRules.Problem.OVERLAPS, check(claims, one, new Area(0, 0, 30, 19), 1, 1000));
    }

    @Test
    void trust() {
        Claim claim = claim(1, SAM, new Area(0, 0, 9, 9));
        assertTrue(claim.allows(SAM, Trust.BUILD));
        assertFalse(claim.allows(ALEX, Trust.USE));
        claim.friends.put(ALEX, new Claim.Friend("Alex", Trust.CHESTS));
        assertTrue(claim.allows(ALEX, Trust.USE));
        assertTrue(claim.allows(ALEX, Trust.CHESTS));
        assertFalse(claim.allows(ALEX, Trust.BUILD));
        claim.friends.clear();
        claim.toggle(Flag.VISITORS);
        assertTrue(claim.allows(ALEX, Trust.USE));
        assertFalse(claim.allows(ALEX, Trust.CHESTS));
    }

    @Test
    void nothingGetsInFromOutside() {
        Claim one = claim(1, SAM, new Area(0, 0, 9, 9));
        Claim next = claim(2, SAM, new Area(10, 0, 19, 9));
        Claim other = claim(3, ALEX, new Area(20, 0, 29, 9));
        assertFalse(Claim.canCross(null, one));
        assertTrue(Claim.canCross(one, null));
        assertTrue(Claim.canCross(one, one));
        assertTrue(Claim.canCross(one, next));
        assertFalse(Claim.canCross(next, other));
    }

    @Test
    void permissionLimits() {
        assertEquals(2500, ClaimRules.limit(List.of("claims.use"), "claims.blocks.", 2500));
        assertEquals(10000, ClaimRules.limit(List.of("claims.blocks.10000", "claims.blocks.3000", "claims.blocks.lots"), "claims.blocks.", 2500));
    }

    @Test
    void names() {
        assertTrue(ClaimRules.validName("My_house-2"));
        assertFalse(ClaimRules.validName("two words"));
        assertFalse(ClaimRules.validName(""));
        assertFalse(ClaimRules.validName(null));
        ClaimMap claims = new ClaimMap();
        claims.add(claim(1, SAM, new Area(0, 0, 9, 9)));
        assertEquals("claim-2", ClaimRules.freeName(claims, SAM));
        assertEquals("claim-1", ClaimRules.freeName(claims, ALEX));
    }

    @Test
    void teamsGetWhatTheOwnerPicked() {
        Claim claim = claim(1, SAM, new Area(0, 0, 10, 10));
        assertFalse(claim.allowsTeam(Trust.USE));
        claim.team = Trust.WORK;
        assertTrue(claim.allowsTeam(Trust.USE));
        assertTrue(claim.allowsTeam(Trust.WORK));
        assertFalse(claim.allowsTeam(Trust.CHESTS));
        assertFalse(claim.allowsTeam(Trust.BUILD));
        // being in the team is checked separately
        assertFalse(claim.allows(ALEX, Trust.USE));
    }

    @Test
    void visitorsCantUseFurnaces() {
        Claim claim = claim(1, SAM, new Area(0, 0, 10, 10));
        claim.toggle(Flag.VISITORS);
        assertTrue(claim.allows(ALEX, Trust.USE));
        assertFalse(claim.allows(ALEX, Trust.WORK));
    }
}
