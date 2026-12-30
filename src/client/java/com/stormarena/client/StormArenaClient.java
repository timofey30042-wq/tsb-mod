package com.stormarena.client;

import com.stormarena.Net;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class StormArenaClient implements ClientModInitializer {
    private Net.State state;
    private boolean wasBlocking;

    @Override
    public void onInitializeClient() {
        KeyBinding punch = key("punch", GLFW.GLFW_KEY_R);
        KeyBinding block = key("block", GLFW.GLFW_KEY_G);
        KeyBinding dash = key("dash", GLFW.GLFW_KEY_V);
        KeyBinding awaken = key("awaken", GLFW.GLFW_KEY_N);
        KeyBinding[] skills = {
                key("skill1", GLFW.GLFW_KEY_Z), key("skill2", GLFW.GLFW_KEY_X),
                key("skill3", GLFW.GLFW_KEY_C), key("skill4", GLFW.GLFW_KEY_B)
        };

        ClientPlayNetworking.registerGlobalReceiver(Net.State.ID, (payload, context) -> state = payload);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            state = null;
            wasBlocking = false;
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || !ClientPlayNetworking.canSend(Net.Action.ID)) return;
            boolean blocking = block.isPressed() && client.currentScreen == null;
            // Resent while held, so blocking resumes after a stun.
            if (blocking) send(Net.BLOCK_ON);
            else if (wasBlocking) send(Net.BLOCK_OFF);
            wasBlocking = blocking;

            while (punch.wasPressed()) send(client.options.jumpKey.isPressed() ? Net.M1_UP : Net.M1);
            while (dash.wasPressed()) send(dashDirection(client));
            while (awaken.wasPressed()) send(Net.AWAKEN);
            for (int i = 0; i < skills.length; i++) {
                while (skills[i].wasPressed()) send(Net.SKILL1 + i);
            }
        });

        HudRenderCallback.EVENT.register((context, tickCounter) -> drawHud(context));
    }

    private static KeyBinding key(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.stormarena." + name,
                InputUtil.Type.KEYSYM, code, "category.stormarena"));
    }

    private static void send(int action) {
        ClientPlayNetworking.send(new Net.Action(action));
    }

    private static int dashDirection(MinecraftClient c) {
        if (c.options.backKey.isPressed()) return Net.DASH_B;
        if (c.options.leftKey.isPressed()) return Net.DASH_L;
        if (c.options.rightKey.isPressed()) return Net.DASH_R;
        return Net.DASH_F;
    }

    private void drawHud(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (state == null || client.options.hudHidden) return;
        int cx = client.getWindow().getScaledWidth() / 2;
        int y = client.getWindow().getScaledHeight() - 92;
        int[] cd = {state.cd1(), state.cd2(), state.cd3(), state.cd4()};
        String[] keys = {"Z", "X", "C", "B"};
        for (int i = 0; i < 4; i++) {
            int x = cx - 78 + i * 40;
            context.fill(x, y, x + 36, y + 20, cd[i] > 0 ? 0xAA333333 : 0xAA1E5AA8);
            String label = cd[i] > 0 ? String.valueOf((cd[i] + 19) / 20) : keys[i];
            context.drawCenteredTextWithShadow(client.textRenderer, label, x + 18, y + 6, 0xFFFFFF);
        }
        int width = state.awaken() > 0 ? state.awaken() * 156 / 400 : state.meter() * 156 / 100;
        context.fill(cx - 78, y - 8, cx + 78, y - 4, 0xAA000000);
        context.fill(cx - 78, y - 8, cx - 78 + width, y - 4, state.awaken() > 0 ? 0xFF55FFFF : 0xFFFFCC33);
        if (state.combo() > 0) {
            context.drawCenteredTextWithShadow(client.textRenderer,
                    Text.translatable("hud.stormarena.combo", state.combo()), cx, y - 20, 0xFFDD55);
        }
    }
}
