package info.xcharlottex.playerclaims;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;

import java.util.EnumSet;
import java.util.Set;

/** What trust it takes to use a block or an item. Anything not listed needs building trust, to be safe. */
final class Handling {

    /** These only open something for the player, nothing in the claim changes. */
    private static final Set<Material> HARMLESS = EnumSet.of(
            Material.CRAFTING_TABLE, Material.ENDER_CHEST, Material.ENCHANTING_TABLE, Material.STONECUTTER,
            Material.GRINDSTONE, Material.LOOM, Material.CARTOGRAPHY_TABLE, Material.SMITHING_TABLE);

    private static final Set<Material> WORKSHOP = EnumSet.of(
            Material.FURNACE, Material.BLAST_FURNACE, Material.SMOKER, Material.BREWING_STAND);

    private static final Set<Material> STORAGE = EnumSet.of(
            Material.CHEST, Material.TRAPPED_CHEST, Material.BARREL, Material.HOPPER, Material.DISPENSER, Material.DROPPER, Material.CRAFTER,
            Material.LECTERN, Material.JUKEBOX, Material.CHISELED_BOOKSHELF,
            Material.DECORATED_POT, Material.COMPOSTER, Material.BEEHIVE, Material.BEE_NEST,
            Material.SWEET_BERRY_BUSH, Material.CAVE_VINES, Material.CAVE_VINES_PLANT);

    /** Items that are used in the air, so pointing at a block with them is fine. */
    private static final Set<Material> USED_IN_AIR = EnumSet.of(
            Material.BOW, Material.CROSSBOW, Material.TRIDENT, Material.SHIELD, Material.MACE,
            Material.POTION, Material.SPLASH_POTION, Material.LINGERING_POTION, Material.EXPERIENCE_BOTTLE,
            Material.ENDER_PEARL, Material.SNOWBALL, Material.EGG, Material.BLUE_EGG, Material.BROWN_EGG,
            Material.WIND_CHARGE, Material.FISHING_ROD, Material.SPYGLASS, Material.GOAT_HORN,
            Material.MAP, Material.FILLED_MAP, Material.COMPASS, Material.RECOVERY_COMPASS, Material.CLOCK,
            Material.WRITABLE_BOOK, Material.WRITTEN_BOOK, Material.FIREWORK_ROCKET, Material.ELYTRA, Material.MILK_BUCKET);

    private Handling() {
    }

    /** What it takes to right-click a block, or null if anyone can. */
    static Trust touching(Block block) {
        Material type = block.getType();
        if (HARMLESS.contains(type)) return null;
        // signs do their own checks when they're edited, and shop signs need to be clicked
        if (Tag.ALL_SIGNS.isTagged(type)) return null;
        if (Tag.DOORS.isTagged(type) || Tag.TRAPDOORS.isTagged(type) || Tag.FENCE_GATES.isTagged(type)
                || Tag.BUTTONS.isTagged(type) || Tag.BEDS.isTagged(type)
                || type == Material.LEVER || type == Material.BELL) return Trust.USE;
        if (WORKSHOP.contains(type) || Tag.ANVIL.isTagged(type)) return Trust.WORK;
        if (STORAGE.contains(type) || Tag.SHULKER_BOXES.isTagged(type) || Tag.COPPER_CHESTS.isTagged(type)
                || Tag.WOODEN_SHELVES.isTagged(type)) return Trust.CHESTS;
        return type.isInteractable() ? Trust.BUILD : null;
    }

    /** What it takes to walk on or into a block, or null if anyone can. */
    static Trust steppingOn(Block block) {
        Material type = block.getType();
        if (type == Material.FARMLAND || type == Material.TURTLE_EGG) return Trust.BUILD;
        if (Tag.PRESSURE_PLATES.isTagged(type) || type == Material.TRIPWIRE) return Trust.USE;
        return null;
    }

    static boolean harmlessItem(Material type, Block on) {
        // water bottles turn dirt into mud
        if (type == Material.POTION && Tag.CONVERTIBLE_TO_MUD.isTagged(on.getType())) return false;
        return type.isAir() || type.isEdible() || USED_IN_AIR.contains(type)
                || Tag.ITEMS_BUNDLES.isTagged(type) || Tag.ITEMS_SPEARS.isTagged(type) || Tag.ITEMS_SWORDS.isTagged(type)
                || Tag.ITEMS_ENCHANTABLE_ARMOR.isTagged(type);
    }
}
