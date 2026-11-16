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
        if (!auditEnabled || state == null || mc.level == null || !state.dimension().equals(mc.level.dimension().location().toString())) {
            clear();
            return;
        }
        double now = NovaClient.now(partial);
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
            brightness = (float) ((0.12 + 1.10 * charge * charge) * fade);
        } else {
            double seconds = blast / 20.0;
            float mix = (float) (0.5 + 0.5 * Math.sin(seconds * 0.45));
            float flash = (float) Math.exp(-seconds * 5.0);
            red = 0.50f + 0.50f * mix;
            green = 0.92f - 0.40f * mix;
            blue = 1.0f - 0.12f * mix;
            red += (1 - red) * flash;
            green += (1 - green) * flash;
            blue += (1 - blue) * flash;
            brightness = (float) ((0.80 + 1.65 * Math.exp(-seconds / 1.25)) * fade);
        }
        // DirectionalLightData stores the direction traveled by light, opposite the source direction.
        LIGHT.setDirection((float) -state.x(), (float) -state.y(), (float) -state.z());
        LIGHT.setColor(red, green, blue).setBrightness(brightness);
        if (handle == null || !handle.isValid()) {
            handle = VeilRenderSystem.renderer().getLightRenderer().addLight(LIGHT);
            LoggerFactory.getLogger("supernovaveil").info("SUPERNOVA_WORLD_LIGHT enabled directional=true occlusion=voxel color={} {} {}", red, green, blue);
        }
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
