package info.xcharlottex.playerclaims;

/** A rectangle of land, from the bottom of the world to the top. The far edges are included. */
record Area(int minX, int minZ, int maxX, int maxZ) {

    /** From any two opposite corners. */
    static Area between(int x1, int z1, int x2, int z2) {
        return new Area(Math.min(x1, x2), Math.min(z1, z2), Math.max(x1, x2), Math.max(z1, z2));
    }

    static Area around(int x, int z, int size) {
        int minX = x - size / 2;
        int minZ = z - size / 2;
        return new Area(minX, minZ, minX + size - 1, minZ + size - 1);
    }

    int width() {
        return maxX - minX + 1;
    }

    int length() {
        return maxZ - minZ + 1;
    }

    /** A long, because two far apart corners don't fit in an int. */
    long blocks() {
        return ((long) maxX - minX + 1) * ((long) maxZ - minZ + 1);
    }

    boolean contains(int x, int z) {
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    boolean overlaps(Area other) {
        return minX <= other.maxX && maxX >= other.minX && minZ <= other.maxZ && maxZ >= other.minZ;
    }

    boolean isCorner(int x, int z) {
        return (x == minX || x == maxX) && (z == minZ || z == maxZ);
    }

    /** The same area with one corner moved somewhere else. */
    Area moveCorner(int fromX, int fromZ, int toX, int toZ) {
        return between(fromX == minX ? maxX : minX, fromZ == minZ ? maxZ : minZ, toX, toZ);
    }

    String size() {
        return width() + " x " + length();
    }
}
