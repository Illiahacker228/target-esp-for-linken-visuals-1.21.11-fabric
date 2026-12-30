package dev.polygonys.targetesp;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class TargetEspClient implements ClientModInitializer {
    public static Config config;

    @Override
    public void onInitializeClient() {
        config = Config.load();

        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("targetesp", "main"));
        KeyBinding menuKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.targetesp.menu", GLFW.GLFW_KEY_RIGHT_SHIFT, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new MenuScreen(null));
            }
        });

        SoulsRenderer renderer = new SoulsRenderer();
        WorldRenderEvents.AFTER_ENTITIES.register(renderer::render);
    }
}
