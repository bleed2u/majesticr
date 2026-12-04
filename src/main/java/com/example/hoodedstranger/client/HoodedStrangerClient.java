package com.example.hoodedstranger.client;

import com.example.hoodedstranger.HoodedStrangerMod;
import com.example.hoodedstranger.item.GunItem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public class HoodedStrangerClient implements ClientModInitializer {
    private static KeyBinding reloadKey;
    private static KeyBinding whistleKey;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(HoodedStrangerMod.HOODED_STRANGER, HoodedStrangerRenderer::new);
        EntityRendererRegistry.register(HoodedStrangerMod.BULLET, BulletRenderer::new);

        reloadKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hoodedstranger.reload",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "category.hoodedstranger"));

        whistleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hoodedstranger.whistle",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "category.hoodedstranger"));

        GunItem.clientShotListener = WeaponAnimations::onShot;

        // The server tells every nearby client who whistles, so everybody sees the animation.
        ClientPlayNetworking.registerGlobalReceiver(HoodedStrangerMod.WHISTLE_ANIM_PACKET,
                (client, handler, buf, responseSender) -> {
                    int entityId = buf.readInt();
                    client.execute(() -> WeaponAnimations.onWhistle(entityId));
                });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            WeaponAnimations.tick(client);
            while (whistleKey.wasPressed()) {
                if (client.player != null && !client.player.isSpectator()) {
                    ClientPlayNetworking.send(HoodedStrangerMod.WHISTLE_PACKET, PacketByteBufs.empty());
                }
            }
            while (reloadKey.wasPressed()) {
                if (client.player != null && client.player.getMainHandStack().getItem() instanceof GunItem) {
                    ClientPlayNetworking.send(HoodedStrangerMod.RELOAD_PACKET, PacketByteBufs.empty());
                }
            }
        });

        // Ammo counter
        HudRenderCallback.EVENT.register((context, tickDelta) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || client.options.hudHidden) {
                return;
            }
            ItemStack stack = client.player.getMainHandStack();
            if (stack.getItem() instanceof GunItem gun) {
                String text = GunItem.isReloading(stack) ? "..." : gun.getAmmo(stack) + " / " + gun.getMagazine();
                int x = context.getScaledWindowWidth() / 2 + 100;
                int y = context.getScaledWindowHeight() - 16;
                context.drawTextWithShadow(client.textRenderer, text, x, y, 0xFFFFFF);

                // Small white dot instead of the normal crosshair (the vanilla one is cancelled by InGameHudMixin).
                if (client.options.getPerspective().isFirstPerson() && !client.player.isSpectator()) {
                    int cx = context.getScaledWindowWidth() / 2;
                    int cy = context.getScaledWindowHeight() / 2;
                    context.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0x80000000);   // faint dark outline
                    context.fill(cx, cy, cx + 1, cy + 1, 0xFFFFFFFF);
                }
            }
        });
    }
}
