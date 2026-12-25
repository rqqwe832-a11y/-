package dev.pvpglass;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class PvpGlass implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("pvpglass", "main"));
        var key = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.pvpglass.open", InputConstants.Type.KEYSYM, InputConstants.KEY_PAGEUP, category));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (key.consumeClick()) {
                if (mc.gui.screen() == null) mc.gui.setScreen(new GlassScreen());
            }
        });
    }
}
