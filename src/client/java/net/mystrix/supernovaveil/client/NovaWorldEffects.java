package net.mystrix.supernovaveil.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.mystrix.supernovaveil.EventState;
import org.joml.Vector3f;

/**
 * Client-only, world-positioned fragments and plasma streams.
 *
 * The supernova itself is an infinitely distant sky direction, so the actual
 * particles are spawned in nearby world coordinates along incoming light rays.
 * They are occluded by terrain, survive camera turns and send zero server packets.
 * Vanilla's particle engine owns their lifetime; no custom GPU buffers or tick lists.
 */
final class NovaWorldEffects {
    private static final RandomSource RANDOM = RandomSource.create();
    private static final ParticleOptions PINK = new DustParticleOptions(new Vector3f(1.0f, 0.24f, 0.53f), 1.35f);
    private static final ParticleOptions TEAL = new DustParticleOptions(new Vector3f(0.29f, 0.97f, 0.85f), 1.15f);
    private static final ParticleOptions AMBER = new DustParticleOptions(new Vector3f(1.0f, 0.58f, 0.17f), 1.0f);
    private static final ParticleOptions VIOLET = new DustParticleOptions(new Vector3f(0.62f, 0.33f, 0.91f), 1.2f);
    private static final double TAU = Math.PI * 2.0;
    // 0=disabled, 1=half density, 2=full. Each client can choose a GPU budget.
    private static final int QUALITY = Math.clamp(Integer.getInteger("supernovaveil.worldParticles", 2), 0, 2);

    private static long eventId = Long.MIN_VALUE;
    private static int ticks;
    // Cached orthonormal basis: D points toward the celestial source.
    private static double dx, dy, dz, rx, ry, rz, ux, uy, uz;

    private NovaWorldEffects() {}

    static void reset() {
        eventId = Long.MIN_VALUE;
        ticks = 0;
    }

    static void tick(Minecraft mc) {
        if (mc.player == null || !NovaClient.activeIn(mc.level)) return;
        EventState event = NovaClient.state;
        if (event == null) return;

        if (event.id() != eventId) {
            eventId = event.id();
            ticks = 0;
            setDirection(event.x(), event.y(), event.z());
        }
        ticks++;
        if (QUALITY == 0 || (QUALITY == 1 && (ticks & 1) == 0)) return;

        double now = NovaClient.now(0.0f);
        double blast = event.blastAge(now);
        double countdown = event.countdown(now);
        double charge = countdown < 0.0 ? 0.0 : Math.clamp(countdown / event.collapseTicks(), 0.0, 1.0);
        if (event.fade(now) < 0.015f) return;

        double cx = mc.player.getX();
        double cy = mc.player.getEyeY();
        double cz = mc.player.getZ();

        if (blast < 0.0) {
            // Slow unstable prominences begin appearing while the star charges.
            int interval = charge > 0.72 ? 2 : 7;
            if (ticks % interval == 0) {
                spawnFragment(mc, cx, cy, cz, AMBER, charge, 0.11);
                if (charge > 0.82) spawnArc(mc, cx, cy, cz, ticks / 20.0, charge, true);
            }
            return;
        }

        // Explosion age is in 20 TPS ticks. Peak: <= 7 sprites per client tick.
        // The emission decreases rapidly as the foreground becomes a nebula.
        if (blast < 90.0) {
            spawnFragment(mc, cx, cy, cz, PINK, 1.0, 0.24);
            spawnFragment(mc, cx, cy, cz, TEAL, 1.0, 0.27);
            if ((ticks & 1) == 0) {
                spawnFragment(mc, cx, cy, cz, VIOLET, 1.0, 0.20);
                spawnArc(mc, cx, cy, cz, blast / 20.0, 1.0, false);
            }
            if (ticks % 5 == 0) spawnSpark(mc, cx, cy, cz);
        } else if (blast < 320.0) {
            if ((ticks & 1) == 0) spawnFragment(mc, cx, cy, cz, PINK, 0.8, 0.15);
            if (ticks % 3 == 0) spawnFragment(mc, cx, cy, cz, TEAL, 0.8, 0.14);
            if (ticks % 5 == 0) spawnArc(mc, cx, cy, cz, blast / 20.0, 0.7, false);
        } else {
            // Sparse residual dust: no permanent particles or busy per-tick loops.
            if (ticks % 9 == 0) spawnFragment(mc, cx, cy, cz,
                    (ticks & 1) == 0 ? VIOLET : TEAL, 0.5, 0.07);
        }
    }

    private static void setDirection(double x, double y, double z) {
        dx = x;
        dy = y;
        dz = z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 0.0001) {
            rx = 1.0; ry = 0.0; rz = 0.0;
            ux = 0.0; uy = 0.0; uz = dy >= 0.0 ? 1.0 : -1.0;
        } else {
            rx = -dz / horizontal;
            ry = 0.0;
            rz = dx / horizontal;
            ux = -rz * dy;
            uy = horizontal;
            uz = rx * dy;
        }
    }

    private static void spawnFragment(Minecraft mc, double cx, double cy, double cz,
                                      ParticleOptions color, double spread, double speed) {
        // A genuine 3D scattering volume located 8-23 blocks toward the source.
        // Spawn positions stay fixed in the level after emission.
        double toward = 8.0 + RANDOM.nextDouble() * 15.0;
        double right = (RANDOM.nextDouble() * 2.0 - 1.0) * 9.0 * spread;
        double up = (RANDOM.nextDouble() * 2.0 - 1.0) * 7.0 * spread;
        double x = cx + dx * toward + rx * right + ux * up;
        double y = cy + dy * toward + ry * right + uy * up;
        double z = cz + dz * toward + rz * right + uz * up;
        double lateral = (RANDOM.nextDouble() - 0.5) * 0.09;
        double vertical = (RANDOM.nextDouble() - 0.5) * 0.09;
        // Streams rush from the star past the player, not across screen UVs.
        mc.level.addParticle(color, x, y, z,
                -dx * speed + rx * lateral + ux * vertical,
                -dy * speed + ry * lateral + uy * vertical,
                -dz * speed + rz * lateral + uz * vertical);
    }

    private static void spawnArc(Minecraft mc, double cx, double cy, double cz,
                                 double seconds, double strength, boolean warming) {
        // Helical ribbons are built from ordinary particles in world-space.
        // 3 short points per call, instead of persistent entities or tessellation.
        double phase = seconds * 2.2 + 0.35 * Math.sin(seconds * 0.8);
        double lane = 3.6 + 1.2 * Math.sin(seconds * 0.83);
        double along = 9.0 + 5.0 * (0.5 + 0.5 * Math.sin(seconds * 0.55));
        ParticleOptions tint = warming ? AMBER : (((ticks / 2) & 1) == 0 ? PINK : TEAL);
        for (int i = 0; i < 3; i++) {
            double angle = phase + i * 0.21;
            double depth = along + i * 1.1;
            double x = cx + dx * depth + rx * Math.cos(angle) * lane + ux * Math.sin(angle) * lane;
            double y = cy + dy * depth + ry * Math.cos(angle) * lane + uy * Math.sin(angle) * lane;
            double z = cz + dz * depth + rz * Math.cos(angle) * lane + uz * Math.sin(angle) * lane;
            mc.level.addParticle(tint, x, y, z,
                    -dx * (0.06 + 0.10 * strength),
                    -dy * (0.06 + 0.10 * strength),
                    -dz * (0.06 + 0.10 * strength));
        }
    }

    private static void spawnSpark(Minecraft mc, double cx, double cy, double cz) {
        double distance = 6.0 + RANDOM.nextDouble() * 10.0;
        double angle = RANDOM.nextDouble() * TAU;
        double spread = 1.5 + RANDOM.nextDouble() * 4.0;
        mc.level.addParticle(ParticleTypes.END_ROD,
                cx + dx * distance + rx * Math.cos(angle) * spread + ux * Math.sin(angle) * spread,
                cy + dy * distance + ry * Math.cos(angle) * spread + uy * Math.sin(angle) * spread,
                cz + dz * distance + rz * Math.cos(angle) * spread + uz * Math.sin(angle) * spread,
                -dx * 0.10, -dy * 0.10, -dz * 0.10);
    }
}
