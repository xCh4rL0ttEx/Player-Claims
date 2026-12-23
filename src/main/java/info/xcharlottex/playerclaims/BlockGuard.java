package info.xcharlottex.playerclaims;

import io.papermc.paper.event.player.PlayerOpenSignEvent;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.block.SpongeAbsorbEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerTakeLecternBookEvent;
import org.bukkit.event.world.PortalCreateEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.List;

/** Protects the blocks in claims, from players and from things reaching in from outside. */
final class BlockGuard implements Listener {

    private final PlayerClaims plugin;

    BlockGuard(PlayerClaims plugin) {
        this.plugin = plugin;
    }

    private void need(Cancellable event, Player player, Block block, Trust trust) {
        if (!plugin.check(player, plugin.claimAt(block), trust)) event.setCancelled(true);
    }

    private boolean canCross(Block from, Block to) {
        return Claim.canCross(plugin.claimAt(from), plugin.claimAt(to));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        need(event, event.getPlayer(), event.getBlock(), Trust.BUILD);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        need(event, event.getPlayer(), event.getBlock(), Trust.BUILD);
        // beds and doors take up more than one block, and could go over the edge
        if (event instanceof BlockMultiPlaceEvent many) {
            for (BlockState state : many.getReplacedBlockStates()) need(event, event.getPlayer(), state.getBlock(), Trust.BUILD);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        need(event, event.getPlayer(), event.getBlock(), Trust.BUILD);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        need(event, event.getPlayer(), event.getBlock(), Trust.BUILD);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSign(SignChangeEvent event) {
        need(event, event.getPlayer(), event.getBlock(), Trust.BUILD);
    }

    // placing one opens it too, and that's already been checked
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onOpenSign(PlayerOpenSignEvent event) {
        if (event.getCause() != PlayerOpenSignEvent.Cause.PLACE) need(event, event.getPlayer(), event.getSign().getBlock(), Trust.BUILD);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHarvest(PlayerHarvestBlockEvent event) {
        need(event, event.getPlayer(), event.getHarvestedBlock(), Trust.CHESTS);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onLectern(PlayerTakeLecternBookEvent event) {
        need(event, event.getPlayer(), event.getLectern().getBlock(), Trust.CHESTS);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block == null) return;
        Player player = event.getPlayer();
        Claim claim = plugin.claimAt(block);

        if (event.getAction() == Action.PHYSICAL) {
            Trust needed = Handling.steppingOn(block);
            if (needed != null && !plugin.can(player, claim, needed)) event.setCancelled(true);
            return;
        }
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            // hitting these does something without breaking them
            if (block.getType() == Material.DRAGON_EGG || block.getType() == Material.NOTE_BLOCK) {
                need(event, player, block, Trust.BUILD);
            }
            return;
        }

        Trust needed = Handling.touching(block);
        if (needed != null && !plugin.check(player, claim, needed)) {
            event.setCancelled(true);
            return;
        }
        // things like boats and armour stands go on the side that was clicked, which might be over the edge
        if (event.getItem() == null || Handling.harmlessItem(event.getItem().getType(), block)) return;
        Claim beside = plugin.claimAt(block.getRelative(event.getBlockFace()));
        if (!plugin.can(player, claim, Trust.BUILD) || !plugin.can(player, beside, Trust.BUILD)) {
            event.setUseItemInHand(Event.Result.DENY);
            // don't nag when a chest opened or it's a shop sign
            boolean used = needed != null || Tag.ALL_SIGNS.isTagged(block.getType()) || event.getHand() != EquipmentSlot.HAND;
            if (!used) plugin.check(player, plugin.can(player, claim, Trust.BUILD) ? beside : claim, Trust.BUILD);
        }
    }

    // explosions, unless the claim allows them

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        keepSafe(event.blockList());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        keepSafe(event.blockList());
    }

    private void keepSafe(List<Block> blocks) {
        blocks.removeIf(block -> {
            Claim claim = plugin.claimAt(block);
            return claim != null && !claim.on(Flag.EXPLOSIONS);
        });
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPrime(TNTPrimeEvent event) {
        Player player = Blame.of(event.getPrimingEntity());
        if (player != null) need(event, player, event.getBlock(), Trust.BUILD);
    }

    // fire

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        Claim claim = plugin.claimAt(event.getBlock());
        if (claim == null) return;
        Player player = event.getPlayer() != null ? event.getPlayer() : Blame.of(event.getIgnitingEntity());
        if (player != null) {
            need(event, player, event.getBlock(), Trust.BUILD);
        } else if (event.getCause() == BlockIgniteEvent.IgniteCause.FLINT_AND_STEEL && event.getIgnitingBlock() != null) {
            // a dispenser
            if (!canCross(event.getIgnitingBlock(), event.getBlock())) event.setCancelled(true);
        } else if (!claim.on(Flag.FIRE)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        Claim claim = plugin.claimAt(event.getBlock());
        if (claim != null && !claim.on(Flag.FIRE)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent event) {
        Material source = event.getSource().getType();
        if (source != Material.FIRE && source != Material.SOUL_FIRE) return;
        Claim claim = plugin.claimAt(event.getBlock());
        if (claim != null && !claim.on(Flag.FIRE)) event.setCancelled(true);
    }

    // things crossing the edge

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent event) {
        if (!canCross(event.getBlock(), event.getToBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onExtend(BlockPistonExtendEvent event) {
        Block piston = event.getBlock();
        if (!canCross(piston, piston.getRelative(event.getDirection())) || reaches(piston, event.getBlocks(), event.getDirection())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onRetract(BlockPistonRetractEvent event) {
        if (reaches(event.getBlock(), event.getBlocks(), event.getDirection())) event.setCancelled(true);
    }

    // check where the blocks are and either side of them, as pulling and pushing go opposite ways
    private boolean reaches(Block piston, List<Block> blocks, BlockFace way) {
        for (Block block : blocks) {
            if (!canCross(piston, block) || !canCross(piston, block.getRelative(way))
                    || !canCross(piston, block.getRelative(way.getOppositeFace()))) return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        if (!(event.getBlock().getBlockData() instanceof Directional facing)) return;
        if (!canCross(event.getBlock(), event.getBlock().getRelative(facing.getFacing()))) event.setCancelled(true);
    }

    // hoppers, both ways, so nothing gets taken or slipped in
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onMoveItem(InventoryMoveItemEvent event) {
        if (event.getSource().getLocation() == null || event.getDestination().getLocation() == null) return;
        Claim from = plugin.claimAt(event.getSource().getLocation());
        Claim to = plugin.claimAt(event.getDestination().getLocation());
        if (from != to && (!Claim.canCross(from, to) || !Claim.canCross(to, from))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onGrow(StructureGrowEvent event) {
        Claim from = plugin.claimAt(event.getLocation());
        event.getBlocks().removeIf(state -> !Claim.canCross(from, plugin.claimAt(state.getBlock())));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFertilize(BlockFertilizeEvent event) {
        Player player = event.getPlayer();
        Claim from = plugin.claimAt(event.getBlock());
        event.getBlocks().removeIf(state -> {
            Claim to = plugin.claimAt(state.getBlock());
            return player == null ? !Claim.canCross(from, to) : !plugin.can(player, to, Trust.BUILD);
        });
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSponge(SpongeAbsorbEvent event) {
        Claim from = plugin.claimAt(event.getBlock());
        event.getBlocks().removeIf(state -> !Claim.canCross(from, plugin.claimAt(state.getBlock())));
    }

    // frost walker and snow golems
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEntityForm(EntityBlockFormEvent event) {
        Claim claim = plugin.claimAt(event.getBlock());
        if (claim == null) return;
        if (event.getEntity() instanceof Player player) {
            if (!plugin.can(player, claim, Trust.BUILD)) event.setCancelled(true);
        } else if (!claim.on(Flag.MOB_DAMAGE)) {
            event.setCancelled(true);
        }
    }

    // a portal can come out inside someone's claim
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPortal(PortalCreateEvent event) {
        Player player = Blame.of(event.getEntity());
        if (event.getReason() == PortalCreateEvent.CreateReason.FIRE && player == null) return;
        for (BlockState state : event.getBlocks()) {
            Claim claim = plugin.claimAt(state.getBlock());
            if (claim == null || (player != null && plugin.can(player, claim, Trust.BUILD))) continue;
            if (player != null) plugin.check(player, claim, Trust.BUILD);
            event.setCancelled(true);
            return;
        }
    }
}
