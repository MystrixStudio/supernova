package net.mystrix.supernovaveil.client;

import foundry.veil.api.client.render.VeilRenderSystem;
import foundry.veil.api.client.render.light.data.DirectionalLightData;
import foundry.veil.api.client.render.light.renderer.LightRenderHandle;
import net.minecraft.client.Minecraft;
import net.mystrix.supernovaveil.EventState;
import org.slf4j.LoggerFactory;

/** One directional deferred light for the distant star; shared event clock and explicit lifetime. */
final class NovaLighting {
    private static final DirectionalLightData LIGHT = new DirectionalLightData().setOcclusionEnabled(true);
    private static LightRenderHandle<DirectionalLightData> handle;
    static boolean auditEnabled = true;
    static float brightness;

    static void update(float partial) {
        var mc = Minecraft.getInstance();
        var state = NovaClient.state;
        if (!auditEnabled || !NovaClient.activeIn(mc.level)) {
            clear();
            return;
        }
        double now = NovaClient.visualNow(partial);
        double blast = state.blastAge(now);
        double charge = state.countdown(now) < 0 ? 0 : Math.clamp(state.countdown(now) / state.collapseTicks(), 0, 1);
        double fade = state.fade(now);
        float red, green, blue;
        if (blast < 0) {
            // Warm stellar light grows as the core compresses and approaches white at the end.
            float heat = (float) EventState.smooth(charge);
            red = 1.0f;
            green = 0.36f + heat * 0.51f;
            blue = 0.07f + heat * 0.56f;
            // Pre-ignition light flickers on terrain as the unstable plasma contracts.
            double instability = EventState.smooth((charge - 0.62) / 0.38);
            double flicker = 0.5 + 0.5 * Math.sin(charge * 94.0 + 2.0 * Math.sin(charge * 17.0));
            brightness = (float) ((0.19 + 1.10 * charge * charge + 0.65 * instability * flicker) * fade);
        } else {
            double seconds = blast / 20.0;
            float mix = (float) (0.5 + 0.5 * Math.sin(seconds * 0.45));
            // Three short energy fronts illuminate actual deferred world surfaces.
            double ignition = pulse(seconds, 0.0, 0.21);
            double echo = pulse(seconds, 0.62, 0.28);
            double recoil = pulse(seconds, 1.47, 0.41);
            double afterFront = pulse(seconds, 3.25, 0.85);
            float flash = (float) Math.clamp(ignition + 0.42 * echo, 0.0, 1.0);
            red = 0.50f + 0.50f * mix;
            green = 0.92f - 0.40f * mix;
            blue = 1.0f - 0.12f * mix;
            red += (1 - red) * flash;
            green += (1 - green) * flash;
            blue += (1 - blue) * flash;
            brightness = (float) ((0.30 + 0.70 * Math.exp(-seconds / 12.0)
                    + 2.15 * ignition + 1.15 * echo + 0.65 * recoil + 0.22 * afterFront) * fade);
        }
        // Strengthen the actual world-surface response without adding extra lights.
        // Two smooth waves share the same event clock as the animated sky shafts.
        // The light travels from StarDirection across real Veil-lit surfaces.
        double eventSeconds = state.age(now) / 20.0;
        float livingPulse = (float) (1.0 + 0.10 * Math.sin(eventSeconds * 1.85)
                                     + 0.045 * Math.sin(eventSeconds * 3.7));
        brightness = Math.min(6.0f, brightness * 1.23f * livingPulse);
        // DirectionalLightData stores the direction traveled by light, opposite the source direction.
        LIGHT.setDirection((float) -state.x(), (float) -state.y(), (float) -state.z());
        LIGHT.setColor(red, green, blue).setBrightness(brightness);
        if (handle == null || !handle.isValid()) {
            handle = VeilRenderSystem.renderer().getLightRenderer().addLight(LIGHT);
            LoggerFactory.getLogger("supernovaveil").info("SUPERNOVA_WORLD_LIGHT enabled directional=true occlusion=voxel color={} {} {}", red, green, blue);
        }
    }

    private static double pulse(double t, double center, double width) {
        double x = (t - center) / width;
        return Math.exp(-x * x);
    }

    static void clear() {
        brightness = 0;
        if (handle != null) {
            handle.free();
            handle = null;
            LoggerFactory.getLogger("supernovaveil").info("SUPERNOVA_WORLD_LIGHT removed");
        }
    }

    static int activeCount() { return handle != null && handle.isValid() ? 1 : 0; }
}
