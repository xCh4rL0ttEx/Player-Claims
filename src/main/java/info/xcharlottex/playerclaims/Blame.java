package info.xcharlottex.playerclaims;

import org.bukkit.entity.AnimalTamer;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LightningStrike;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Vehicle;

/** Works out which player is behind something, like whoever shot an arrow or lit some TNT. */
final class Blame {

    private Blame() {
    }

    /** Null if it wasn't a player. */
    static Player of(Entity entity) {
        // a few steps is enough, like a player's TNT lit by their arrow
        Object next = entity;
        for (int i = 0; i < 5 && next != null; i++) {
            if (next instanceof Player player) return player;
            next = switch (next) {
                case Projectile projectile -> projectile.getShooter();
                case TNTPrimed tnt -> tnt.getSource();
                case AreaEffectCloud cloud -> cloud.getSource();
                case LightningStrike strike -> strike.getCausingEntity();
                case Tameable pet -> online(pet.getOwner());
                case Vehicle vehicle -> vehicle.getPassengers().isEmpty() ? null : vehicle.getPassengers().getFirst();
                default -> null;
            };
        }
        return null;
    }

    private static Player online(AnimalTamer owner) {
        return owner instanceof Player player ? player : null;
    }
}
