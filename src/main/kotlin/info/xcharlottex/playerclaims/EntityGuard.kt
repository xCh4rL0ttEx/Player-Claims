package info.xcharlottex.playerclaims

import io.papermc.paper.event.entity.ItemTransportingEntityValidateTargetEvent
import org.bukkit.Material
import org.bukkit.Tag
import org.bukkit.block.Block
import org.bukkit.entity.Allay
import org.bukkit.entity.Enemy
import org.bukkit.entity.Entity
import org.bukkit.entity.FallingBlock
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Minecart
import org.bukkit.entity.Boat
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.entity.Tameable
import org.bukkit.event.Cancellable
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.AreaEffectCloudApplyEvent
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.entity.EntityCombustByEntityEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityDamageEvent.DamageCause
import org.bukkit.event.entity.EntityInteractEvent
import org.bukkit.event.entity.EntityPlaceEvent
import org.bukkit.event.entity.PlayerLeashEntityEvent
import org.bukkit.event.entity.PotionSplashEvent
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.hanging.HangingBreakByEntityEvent
import org.bukkit.event.hanging.HangingBreakEvent
import org.bukkit.event.hanging.HangingPlaceEvent
import org.bukkit.event.player.PlayerArmorStandManipulateEvent
import org.bukkit.event.player.PlayerBucketEntityEvent
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerShearEntityEvent
import org.bukkit.event.player.PlayerUnleashEntityEvent
import org.bukkit.event.vehicle.VehicleDamageEvent
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.projectiles.BlockProjectileSource

/** Protects animals, item frames, armour stands and boats, and stops mobs changing blocks. */
internal class EntityGuard(private val plugin: PlayerClaims) : Listener {

    private fun Cancellable.need(player: Player, at: Entity, trust: Trust) {
        if (!plugin.check(player, plugin.claimAt(at.location), trust)) isCancelled = true
    }

    private fun mine(player: Player, entity: Entity) = entity is Tameable && entity.owner?.uniqueId == player.uniqueId

    /** What it takes to use something, or null if anyone can. */
    private fun touching(entity: Entity): Trust? = when (entity) {
        is Player -> null
        is Enemy -> null
        is ArmorStand -> Trust.BUILD
        is InventoryHolder, is Allay -> Trust.CHESTS
        is Boat, is Minecart -> Trust.USE
        is LivingEntity -> Trust.CHESTS
        else -> Trust.BUILD
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onTouch(event: PlayerInteractEntityEvent) {
        val needed = touching(event.rightClicked) ?: return
        if (!mine(event.player, event.rightClicked)) event.need(event.player, event.rightClicked, needed)
    }

    // armour stands use this one, and it has its own list of listeners
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onTouchAt(event: PlayerInteractAtEntityEvent) {
        if (event.rightClicked is ArmorStand) event.need(event.player, event.rightClicked, Trust.BUILD)
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onArmorStand(event: PlayerArmorStandManipulateEvent) = event.need(event.player, event.rightClicked, Trust.BUILD)

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onShear(event: PlayerShearEntityEvent) = event.need(event.player, event.entity, Trust.CHESTS)

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onLeash(event: PlayerLeashEntityEvent) {
        if (!mine(event.player, event.entity)) event.need(event.player, event.entity, Trust.CHESTS)
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onUnleash(event: PlayerUnleashEntityEvent) {
        if (!mine(event.player, event.entity)) event.need(event.player, event.entity, Trust.CHESTS)
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onBucket(event: PlayerBucketEntityEvent) = event.need(event.player, event.entity, Trust.CHESTS)

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onPlace(event: EntityPlaceEvent) {
        event.need(event.player ?: return, event.entity, Trust.BUILD)
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onHang(event: HangingPlaceEvent) {
        event.need(event.player ?: return, event.entity, Trust.BUILD)
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onUnhang(event: HangingBreakEvent) {
        val claim = plugin.claimAt(event.entity.location) ?: return
        val player = (event as? HangingBreakByEntityEvent)?.let { Blame.of(it.remover) }
        when {
            player != null -> event.need(player, event.entity, Trust.BUILD)
            event.cause == HangingBreakEvent.RemoveCause.EXPLOSION -> if (!claim.on(Flag.EXPLOSIONS)) event.isCancelled = true
            event is HangingBreakByEntityEvent -> if (!claim.on(Flag.MOB_DAMAGE)) event.isCancelled = true
        }
    }

    // getting hurt

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onHurt(event: EntityDamageEvent) {
        val victim = event.entity
        if (event is EntityDamageByEntityEvent) {
            val player = Blame.of(event.damager)
            if (player != null) {
                if (!canHurt(player, victim)) event.isCancelled = true
                return
            }
            // a dispenser shooting in from outside
            val source = (event.damager as? Projectile)?.shooter as? BlockProjectileSource
            if (source != null && victim !is Player && victim !is Enemy &&
                !Claim.canCross(plugin.claimAt(source.block), plugin.claimAt(victim.location))) {
                event.isCancelled = true
                return
            }
        }
        val blast = event.cause == DamageCause.ENTITY_EXPLOSION || event.cause == DamageCause.BLOCK_EXPLOSION
        if (blast && victim !is Player && victim !is Enemy) {
            val claim = plugin.claimAt(victim.location) ?: return
            if (!claim.on(Flag.EXPLOSIONS)) event.isCancelled = true
        }
    }

    private fun canHurt(player: Player, victim: Entity): Boolean {
        if (victim == player) return true
        if (victim is Player) {
            // both places count, so nobody can shoot out from somewhere safe
            val off = listOfNotNull(plugin.claimAt(victim.location), plugin.claimAt(player.location)).any { !it.on(Flag.PVP) }
            if (off) player.sendActionBar(plugin.settings().message("no-pvp"))
            return !off
        }
        // monsters are always fair game, unless someone has named one to keep it
        if (victim is Enemy && victim.customName() == null) return true
        // knocking back a ghast's fireball
        if (mine(player, victim) || victim is Projectile) return true
        val needed = if (victim is LivingEntity && victim !is ArmorStand) Trust.CHESTS else Trust.BUILD
        return plugin.check(player, plugin.claimAt(victim.location), needed)
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onSetAlight(event: EntityCombustByEntityEvent) {
        val player = Blame.of(event.combuster) ?: return
        if (!canHurt(player, event.entity)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onVehicle(event: VehicleDamageEvent) {
        val claim = plugin.claimAt(event.vehicle.location) ?: return
        val player = Blame.of(event.attacker)
        when {
            player != null -> event.need(player, event.vehicle, Trust.BUILD)
            event.attacker is Enemy && !claim.on(Flag.MOB_DAMAGE) -> event.isCancelled = true
        }
    }

    // healing and speed are fine to throw at people
    private fun harmful(effects: Collection<PotionEffect>) = effects.any { it.type.effectCategory == PotionEffectType.Category.HARMFUL }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onSplash(event: PotionSplashEvent) {
        if (!harmful(event.potion.effects)) return
        val player = Blame.of(event.potion) ?: return
        for (hit in event.affectedEntities) if (!canHurt(player, hit)) event.setIntensity(hit, 0.0)
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onCloud(event: AreaEffectCloudApplyEvent) {
        val cloud = event.entity
        if (cloud.basePotionType != null && !harmful(cloud.customEffects + cloud.basePotionType!!.potionEffects)) return
        val player = Blame.of(event.entity) ?: return
        event.affectedEntities.removeIf { !canHurt(player, it) }
    }

    // mobs and arrows changing blocks

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onChange(event: EntityChangeBlockEvent) {
        val claim = plugin.claimAt(event.block)
        val entity = event.entity
        if (entity is FallingBlock) {
            // sand and anvils dropped in from next door. Fine if it's only just starting to fall
            if (event.block.type == entity.blockData.material) return
            val from = entity.origin ?: return
            if (Claim.canCross(plugin.claimAt(from), claim)) return
            event.isCancelled = true
            if (entity.dropItem) entity.world.dropItemNaturally(entity.location, ItemStack(entity.blockData.material))
            return
        }
        if (claim == null) return
        val player = if (entity is Tameable) null else Blame.of(entity)
        when {
            player != null -> event.need(player, event.block, Trust.BUILD)
            entity is Enemy || entity is Projectile -> if (!claim.on(Flag.MOB_DAMAGE)) event.isCancelled = true
        }
    }

    private fun Cancellable.need(player: Player, at: Block, trust: Trust) {
        if (!plugin.check(player, plugin.claimAt(at), trust)) isCancelled = true
    }

    // arrows pressing buttons, and mobs trampling crops
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onStep(event: EntityInteractEvent) {
        val claim = plugin.claimAt(event.block) ?: return
        val player = Blame.of(event.entity)
        val needed = Handling.steppingOn(event.block) ?: if (Tag.BUTTONS.isTagged(event.block.type)) Trust.USE else return
        when {
            player != null -> if (!plugin.can(player, claim, needed)) event.isCancelled = true
            needed == Trust.BUILD && !claim.on(Flag.MOB_DAMAGE) -> event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onShot(event: ProjectileHitEvent) {
        val block = event.hitBlock ?: return
        val needed = when (block.type) {
            Material.DECORATED_POT, Material.CHORUS_FLOWER, Material.POINTED_DRIPSTONE, Material.TNT, Material.CAMPFIRE,
            Material.SOUL_CAMPFIRE -> Trust.BUILD
            Material.TARGET, Material.BELL -> Trust.USE
            else -> if (Tag.CANDLES.isTagged(block.type) || Tag.CANDLE_CAKES.isTagged(block.type)) Trust.BUILD else return
        }
        val claim = plugin.claimAt(block) ?: return
        val shooter = event.entity.shooter
        val allowed = when (shooter) {
            is Player -> plugin.can(shooter, claim, needed)
            is BlockProjectileSource -> Claim.canCross(plugin.claimAt(shooter.block), claim)
            else -> claim.on(Flag.MOB_DAMAGE)
        }
        if (!allowed) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onSpawn(event: CreatureSpawnEvent) {
        if (event.entity !is Enemy || event.spawnReason !in NATURAL) return
        val claim = plugin.claimAt(event.location) ?: return
        if (!claim.on(Flag.MONSTERS)) event.isCancelled = true
    }

    // copper golems can't carry things out of a claim they don't live in
    @EventHandler(priority = EventPriority.LOW)
    fun onGolem(event: ItemTransportingEntityValidateTargetEvent) {
        if (event.isAllowed && !Claim.canCross(plugin.claimAt(event.entity.location), plugin.claimAt(event.block))) event.isAllowed = false
    }

    private companion object {
        // not spawners, eggs or anything someone did on purpose
        val NATURAL = setOf(SpawnReason.NATURAL, SpawnReason.REINFORCEMENTS, SpawnReason.PATROL, SpawnReason.JOCKEY,
            SpawnReason.MOUNT, SpawnReason.LIGHTNING, SpawnReason.VILLAGE_INVASION)
    }
}
