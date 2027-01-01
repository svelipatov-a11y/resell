package ru.perekup.client;

import com.google.gson.Gson;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import ru.perekup.ModContent;
import ru.perekup.Net;
import ru.perekup.core.View;

public class PerekupClient implements ClientModInitializer {
    static View view;
    static KeyBinding key;

    static void send(String action, long id, long value) {
        ClientPlayNetworking.send(new Net.ActionC2S(action, id, value));
    }

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ModContent.TRADER, TraderRenderer::new);
        key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.perekup.phone", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "category.perekup"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    client.setScreen(new PhoneScreen());
                    send("sync", 0, 0);
                }
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(Net.StateS2C.ID, (payload, context) -> {
            view = new Gson().fromJson(payload.json(), View.class);
            if (view.open && !(context.client().currentScreen instanceof PhoneScreen)) {
                context.client().setScreen(new PhoneScreen());
            }
            if (view.tab >= 0 && context.client().currentScreen instanceof PhoneScreen screen) screen.select(view.tab);
        });

        // не показываем данные прошлого сервера
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> view = null);
    }
}
