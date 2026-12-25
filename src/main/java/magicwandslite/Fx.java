package magicwandslite;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Particles and sounds. */
final class Fx {
    // Some particles were renamed in 1.20.5, so both names are tried.
    private static final Particle DUST = find("DUST", "REDSTONE");
    static final Particle SPARK = find("FIREWORK", "FIREWORKS_SPARK");
    static final int WHITE = 0xFFFFFF;

    /** Set from config.yml. */
    static double density = 1;

    private Fx() {}

    private static Particle find(String... names) {
        for (String name : names) {
            try {
                return Particle.valueOf(name);
            } catch (IllegalArgumentException ignored) {
                // a different server version
            }
        }
        throw new IllegalStateException("This server version has no particle " + names[0]);
    }

    static void dust(Location at, int color, double size) {
        if (density < 1 && Math.random() > density) return;
        at.getWorld().spawnParticle(DUST, at, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(color), (float) size));
    }

    static void burst(Location at, Particle p, int count, double spread, double speed) {
        at.getWorld().spawnParticle(p, at, Math.max(1, (int) (count * density)), spread, spread, spread, speed);
    }

    static void sound(Location at, String key, double pitch) {
        at.getWorld().playSound(at, key, 1f, (float) pitch);
    }

    static Vector right(Location look) {
        double yaw = Math.toRadians(look.getYaw());
        return new Vector(-Math.cos(yaw), 0, -Math.sin(yaw));
    }

    static Location wandTip(Player p) {
        Location eye = p.getEyeLocation();
        return eye.clone().add(eye.getDirection().multiply(0.9)).add(right(eye).multiply(0.35)).subtract(0, 0.3, 0);
    }

    private static Location around(Location center, Vector normal, double angle, double radius) {
        Vector helper = Math.abs(normal.getY()) > 0.95 ? new Vector(1, 0, 0) : new Vector(0, 1, 0);
        Vector side = normal.clone().crossProduct(helper).normalize();
        Vector up = side.clone().crossProduct(normal).normalize();
        return center.clone().add(side.multiply(Math.cos(angle) * radius)).add(up.multiply(Math.sin(angle) * radius));
    }

    /** A circle perpendicular to the direction normal. */
    static void disc(Location center, Vector normal, double radius, int color, int points, double size) {
        for (int i = 0; i < points; i++) dust(around(center, normal, 2 * Math.PI * i / points, radius), color, size);
    }

    static void ring(Location center, double radius, int color, int points) {
        disc(center, new Vector(0, 1, 0), radius, color, points, 1);
    }

    static void sphere(Location center, double radius, int color, int points, double size, double spin) {
        for (int i = 0; i < points; i++) {
            double y = 1 - 2 * (i + 0.5) / points;
            double r = Math.sqrt(1 - y * y);
            double a = i * 2.39996 + spin;
            dust(center.clone().add(Math.cos(a) * r * radius, y * radius, Math.sin(a) * r * radius), color, size);
        }
    }

    /** One piece of a flying beam. */
    static void beam(Spell spell, Location from, Vector dir, double length, double travelled) {
        for (double d = 0; d < length; d += 0.2) {
            Location at = from.clone().add(dir.clone().multiply(d));
            double t = travelled + d;
            if (spell == Spell.FULGORA) {
                dust(at, spell.color, 1.5);
                dust(around(at, dir, t * 2.4, 0.2), WHITE, 0.5);
                if (Math.random() < 0.15) burst(at, Particle.ELECTRIC_SPARK, 1, 0.1, 0.05);
            } else {
                dust(at, WHITE, 0.6);
                if (t % 1 < 0.2) disc(at, dir, 0.2 + (t % 4) * 0.12, spell.color, 12, 0.7);
            }
        }
    }
}
