package net.mystrix.supernovaveil.client;

import foundry.veil.api.client.render.VeilRenderSystem;
import foundry.veil.api.quasar.particle.ParticleEmitter;
import foundry.veil.api.quasar.particle.ParticleSystemManager;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.mystrix.supernovaveil.EventState;
import org.slf4j.LoggerFactory;

/**
 * Client-only falling plasma rain, emitted by Veil/Quasar, not vanilla screen
 * particles. Every burst is anchored to the actual heightmap near the player.
 * Quasar supplies downward velocity, gravity, fullbright material and collision.
 */
final class NovaWorldEffects {
    private static final ResourceLocation RAIN = ResourceLocation.fromNamespaceAndPath(
            "supernovaveil", "supernova_rain");
    private static final RandomSource RANDOM = RandomSource.create();
    // 0 disabled, 1 reduced, 2 normal; GPU/particle costs remain local per client.
    private static final int QUALITY = Math.clamp(
            Integer.getInteger("supernovaveil.worldParticles", 2), 0, 2);
    private static long eventId = Long.MIN_VALUE;
    private static int ticks;
    private static boolean warnedMissing;

    private NovaWorldEffects() {}

    static void reset() {
        eventId = Long.MIN_VALUE;
        ticks = 0;
        warnedMissing = false;
        // Veil releases its own transient emitters on expiry/world change.
        // There are no persistent systems or GPU buffers owned by this class.
    }

    static void tick(Minecraft mc) {
        if (QUALITY == 0 || mc.level == null || mc.player == null
                || !NovaClient.activeIn(mc.level)) return;
        EventState event = NovaClient.state;
        if (event == null) return;

        if (event.id() != eventId) {
            eventId = event.id();
            ticks = 0;
            warnedMissing = false;
        }
        ticks++;
        double now = NovaClient.now(0.0f);
        if (event.fade(now) < 0.015f) return;
        double blast = event.blastAge(now);
        double countdown = event.countdown(now);
        double charge = countdown < 0.0 ? 0.0
                : Math.clamp(countdown / event.collapseTicks(), 0.0, 1.0);

        // No more particles distributed through the player's sky view.
        // Only short world-space showers above solid loaded terrain.
        if (blast < 0.0 && charge < 0.50) return;
        int interval = blast < 0.0 ? 12
                : blast < 100.0 ? 4
                : blast < 330.0 ? 7 : 14;
        if (QUALITY == 1) interval *= 2;
        if (ticks % interval != 0) return;

        int x = Mth.floor(mc.player.getX()) + RANDOM.nextInt(29) - 14;
        int z = Mth.floor(mc.player.getZ()) + RANDOM.nextInt(29) - 14;
        // Match Veil shader ground-impact cells: stable hotspots in world XYZ.
        x = Math.floorDiv(x, 11) * 11 + 5;
        z = Math.floorDiv(z, 11) * 11 + 5;
        // A client cannot query arbitrary, unrendered chunks cheaply.
        if (!mc.level.hasChunk(x >> 4, z >> 4)) return;
        int top = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (top <= mc.level.getMinBuildHeight() + 1) return;

        // Avoid sprinkling from the tops of distant mountains or far above
        // a player in a cave. All emitters start just over local ground.
        if (Math.abs(top - mc.player.getY()) > 22.0) return;
        double originY = top + 5.5 + RANDOM.nextDouble() * 3.5;

        try {
            ParticleSystemManager particles = VeilRenderSystem.renderer().getParticleManager();
            ParticleEmitter emitter = particles.createEmitter(RAIN);
            if (emitter == null) {
                warnMissing("Quasar emitter supernovaveil:supernova_rain not loaded", null);
                return;
            }
            emitter.setPosition(new Vec3(x + 0.5, originY, z + 0.5));
            particles.addParticleSystem(emitter);
        } catch (RuntimeException e) {
            // Resource reloads or invalid user packs must not crash the client.
            warnMissing("Could not spawn Veil falling supernova plasma", e);
        }
    }

    private static void warnMissing(String message, RuntimeException cause) {
        if (warnedMissing) return;
        warnedMissing = true;
        if (cause == null) {
            LoggerFactory.getLogger("supernovaveil").warn(message);
        } else {
            LoggerFactory.getLogger("supernovaveil").warn(message, cause);
        }
    }
}
