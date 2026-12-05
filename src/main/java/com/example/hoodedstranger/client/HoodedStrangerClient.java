package com.example.hoodedstranger.client;

import com.example.hoodedstranger.HoodedStrangerMod;
import com.example.hoodedstranger.item.GunItem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.resource.ResourceType;
import org.lwjgl.glfw.GLFW;

public class HoodedStrangerClient implements ClientModInitializer {
    private static KeyBinding reloadKey;
    private static KeyBinding whistleKey;
    private static KeyBinding shoulderKey;

    @Override
    public void onInitializeClient() {
        CrosshairConfig.load();
        // knees and elbows that really bend (PlayerAnimator + Bendy-lib); harmless if Bendy-lib is not installed
        PlayerAnimBridge.init();
        // every world starts in third person
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                client.execute(() -> client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK)));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED
                .register(GtaMovement::migrateKeys);
        LoadingScreens.register();
        OptionsHook.register();
        EntityRendererRegistry.register(HoodedStrangerMod.HOODED_STRANGER, HoodedStrangerRenderer::new);
        EntityRendererRegistry.register(HoodedStrangerMod.BULLET, BulletRenderer::new);

        reloadKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hoodedstranger.reload",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "category.hoodedstranger"));
        whistleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hoodedstranger.whistle",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "category.hoodedstranger"));
        shoulderKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hoodedstranger.shoulder",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_X, "category.hoodedstranger"));

        // walk / run cycles of the mob are read from its animation file
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(MobGait.INSTANCE);

        GunItem.clientShotListener = WeaponAnimations::onShot;

        // Left click shoots: with a gun in the hand the vanilla attack / block breaking is cancelled.
        ClientPreAttackCallback.EVENT.register((client, player, clickCount) -> ShootInput.holdsGun(client));

        // The server tells every nearby client who whistles, so everybody sees the animation.
        ClientPlayNetworking.registerGlobalReceiver(HoodedStrangerMod.WHISTLE_ANIM_PACKET,
                (client, handler, buf, responseSender) -> {
                    int entityId = buf.readInt();
                    client.execute(() -> WeaponAnimations.onWhistle(entityId));
                });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            WeaponAnimations.tick(client);
            LocomotionAnimator.tick(client);
            CameraController.tick(client);
            MiniMap.tick(client);
            AimZoom.tick(client);
            BigMap.tick(client);
            Waypoints.tick(client);
            // safety net: if the replacement in MinecraftClientMixin did not apply, swap the vanilla pause menu here
            if (PauseMenuScreen.enabled && client.currentScreen instanceof GameMenuScreen) {
                client.setScreen(new PauseMenuScreen());
            }
            if (HoodedTitleScreen.enabled && client.currentScreen != null
                    && client.currentScreen.getClass() == net.minecraft.client.gui.screen.TitleScreen.class) {
                client.setScreen(new HoodedTitleScreen());
            }
            ShootInput.tick(client);
            alignBodyWithAim(client);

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
            while (shoulderKey.wasPressed()) {
                CameraController.swapShoulder();
            }
        });

        HudRenderCallback.EVENT.register(HudRenderer::render);
    }

    /** Third person with a gun: the body turns where the crosshair points, like in a shooter. */
    private static void alignBodyWithAim(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || !ShootInput.holdsGun(client) || !CameraController.isThirdPersonBack(client)
                || !CameraController.facingCamera(client)) {
            return;
        }
        player.prevBodyYaw = player.getYaw();
        player.bodyYaw = player.getYaw();
    }
}
