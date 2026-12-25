package magicwandslite;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** A flying spell. A shield sends it back once, two opposing spells cancel each other. */
final class Bolt {
    private static final double SPEED = 1.6;

    private final MagicWandsLite plugin;
    final Spell spell;
    private final double range;
    private final Vector fromWand;
    Player owner;
    private Vector dir;
    private final Location pos;
    private Location previous;
    private double travelled;
    private boolean reflected;
    boolean over;

    Bolt(MagicWandsLite plugin, Player owner, Spell spell) {
        this.plugin = plugin;
        this.owner = owner;
        this.spell = spell;
        this.range = plugin.getConfig().getDouble(spell.path("range"));
        this.pos = owner.getEyeLocation();
        this.previous = pos.clone();
        this.dir = pos.getDirection();
        // The beam leaves the wand and gradually lines up with the crosshair.
        this.fromWand = Fx.right(pos).multiply(0.35).setY(-0.3);
    }

    void tick() {
        double step = Math.min(SPEED, range - travelled);
        if (step <= 0.01 || !owner.isOnline() || !owner.getWorld().equals(pos.getWorld())) {
            end();
            return;
        }
        RayTraceResult hit = pos.getWorld().rayTrace(pos, dir, step, FluidCollisionMode.NEVER, true, 0.3, e -> plugin.isTarget(owner, e));
        double length = hit == null ? step : hit.getHitPosition().distance(pos.toVector());
        Location drawn = pos.clone();
        // The first bit is not drawn so that it does not block the view.
        double skip = travelled == 0 && !reflected ? Math.min(0.8, length) : 0;
        if (!reflected) drawn.add(fromWand.clone().multiply(Math.max(0, 1 - travelled / 6)));
        Fx.beam(spell, drawn.add(dir.clone().multiply(skip)), dir, length - skip, travelled);
        previous = pos.clone();
        pos.add(dir.clone().multiply(length));
        travelled += length;

        if (meetsAnother() || hit == null) return;
        if (hit.getHitEntity() instanceof LivingEntity target) {
            if (target instanceof Player p && plugin.shielded(p)) {
                bounce(p);
                return;
            }
            plugin.hit(owner, target, spell);
        }
        end();
    }

    private void bounce(Player p) {
        plugin.shieldHit(p, pos);
        if (reflected) {
            over = true;
            return;
        }
        reflected = true;
        owner = p;
        dir = dir.clone().multiply(-1);
        previous = pos.clone();
        travelled = 0;
    }

    private boolean meetsAnother() {
        for (Bolt other : plugin.bolts) {
            if (other == this || other.over || other.owner.equals(owner) || !other.pos.getWorld().equals(pos.getWorld())) continue;
            if (dir.dot(other.dir) > -0.5 || !plugin.isTarget(owner, other.owner) || !passed(other)) continue;
            over = true;
            other.over = true;
            Fx.burst(pos, Fx.SPARK, 40, 0.1, 0.25);
            Fx.burst(pos, Particle.ELECTRIC_SPARK, 30, 0.3, 0.6);
            Fx.sound(pos, "entity.lightning_bolt.thunder", 1.8);
            plugin.animate(6, n -> Fx.sphere(pos, 0.3 + n * 0.25, n % 2 == 0 ? spell.color : other.spell.color, 30, 0.7, n));
            return true;
        }
        return false;
    }

    /** Did the two spells just pass close by? */
    private boolean passed(Bolt other) {
        for (double i = 0; i <= 1; i += 0.25) {
            for (double j = 0; j <= 1; j += 0.25) {
                if (between(i).distanceSquared(other.between(j)) < 1.7) return true;
            }
        }
        return false;
    }

    private Vector between(double t) {
        return previous.toVector().multiply(1 - t).add(pos.toVector().multiply(t));
    }

    private void end() {
        over = true;
        boolean stun = spell == Spell.FULGORA;
        Fx.burst(pos, stun ? Fx.SPARK : Particle.CLOUD, stun ? 20 : 25, stun ? 0.1 : 0.3, 0.17);
        plugin.wave(pos, spell, stun ? 1.6 : 2.5);
    }
}
