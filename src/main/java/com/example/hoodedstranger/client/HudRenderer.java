package com.example.hoodedstranger.client;

import com.example.hoodedstranger.HoodedStrangerMod;
import com.example.hoodedstranger.item.GunItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

/**
 * HUD: minimap in the bottom-left corner with the health bar and the armor bar under it, a thin hunger bar and an
 * air bar (only under water), a crosshair for the weapons and the ammo counter.
 */
public final class HudRenderer {
    /** The vanilla hearts / armor / hunger / air are hidden (InGameHudMixin) and replaced by the bars below. */
    public static boolean replaceVanillaStatus = true;

    private static final int MARGIN = 8;
    private static final int MAP_W = 112;
    private static final int MAP_H = 74;
    private static final int BAR_H = 6;
    private static final int THIN_H = 3;
    /** Height of everything that is drawn in the corner (used to lift the chat above it). */
    private static final int TOTAL_H = MAP_H + 4 + BAR_H + 3 + BAR_H + 3 + THIN_H;

    private HudRenderer() {
    }

    public static boolean replacesStatus() {
        MinecraftClient client = MinecraftClient.getInstance();
        return replaceVanillaStatus && client.player != null;
    }

    /** How far the chat is moved up so recent messages are not drawn over the minimap. */
    public static int chatLift() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden || client.currentScreen instanceof ChatScreen) {
            return 0;
        }
        return TOTAL_H - 24;
    }

    public static void render(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.options.hudHidden) {
            return;
        }
        ItemStack stack = player.getMainHandStack();
        if (stack.getItem() instanceof GunItem gun) {
            drawAmmo(context, client, stack, gun);
        }
        drawCrosshair(context, client, player, stack);
        if (client.currentScreen instanceof ChatScreen) {
            return;     // the chat input sits where the minimap is
        }

        int height = context.getScaledWindowHeight();
        int x = MARGIN + 2;
        int y = height - MARGIN - TOTAL_H;

        MiniMap.render(context, client, x, y, MAP_W, MAP_H, tickDelta);

        int by = y + MAP_H + 4;
        boolean bars = client.interactionManager != null && client.interactionManager.hasStatusBars();
        if (!bars) {
            return;
        }
        float maxHealth = Math.max(1.0F, player.getMaxHealth());
        float health = player.getHealth();
        float healthFrac = health / maxHealth;
        int healthColor = 0xFF4CB84F;
        if (healthFrac < 0.3F) {
            float pulse = 0.5F + 0.5F * MathHelper.sin((player.age + tickDelta) * 0.5F);
            healthColor = blend(0xFFD32F2F, 0xFFFF8A80, pulse);
        }
        bar(context, x, by, MAP_W, BAR_H, healthFrac, healthColor, 0xFF1B2A1C);
        float absorption = player.getAbsorptionAmount();
        if (absorption > 0.0F) {
            int gold = Math.round(MAP_W * MathHelper.clamp(absorption / maxHealth, 0.0F, 1.0F));
            context.fill(x, by + BAR_H - 2, x + gold, by + BAR_H, 0xFFFFD54F);
        }

        by += BAR_H + 3;
        bar(context, x, by, MAP_W, BAR_H, player.getArmor() / 20.0F, 0xFF4F8FE0, 0xFF1A2230);

        by += BAR_H + 3;
        bar(context, x, by, MAP_W, THIN_H, player.getHungerManager().getFoodLevel() / 20.0F, 0xFFE0A030, 0xFF2A2214);
        if (player.getAir() < player.getMaxAir()) {
            bar(context, x, y - 7, MAP_W, THIN_H,
                    Math.max(0, player.getAir()) / (float) player.getMaxAir(), 0xFF7FD6FF, 0xFF16303A);
        }
    }

    private static void bar(DrawContext context, int x, int y, int w, int h, float fraction, int fill, int background) {
        context.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF000000);
        context.fill(x, y, x + w, y + h, background);
        int filled = Math.round(w * MathHelper.clamp(fraction, 0.0F, 1.0F));
        if (filled > 0) {
            context.fill(x, y, x + filled, y + h, fill);
            if (h >= 4) {
                context.fill(x, y, x + filled, y + 1, blend(fill, 0xFFFFFFFF, 0.35F));
            }
        }
    }

    private static int blend(int a, int b, float t) {
        int r = (int) MathHelper.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) MathHelper.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) MathHelper.lerp(t, a & 255, b & 255);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static void drawAmmo(DrawContext context, MinecraftClient client, ItemStack stack, GunItem gun) {
        String text = GunItem.isReloading(stack) ? "..." : gun.getAmmo(stack) + " / " + gun.getMagazine();
        int x = context.getScaledWindowWidth() / 2 + 100;
        int y = context.getScaledWindowHeight() - 16;
        context.drawTextWithShadow(client.textRenderer, text, x, y, 0xFFFFFF);
    }

    /**
     * Guns: a small cross that opens a little when moving or shooting (first and third person). Knife in third
     * person: a dot, because vanilla hides its crosshair there.
     */
    private static void drawCrosshair(DrawContext context, MinecraftClient client, ClientPlayerEntity player,
                                      ItemStack stack) {
        if (player.isSpectator() || client.currentScreen != null) {
            return;
        }
        boolean first = client.options.getPerspective().isFirstPerson();
        int cx = context.getScaledWindowWidth() / 2;
        int cy = context.getScaledWindowHeight() / 2;
        if (stack.getItem() instanceof GunItem) {
            float tickDelta = client.getTickDelta();
            float open = 3.0F + 6.0F * WeaponAnimations.kick(player, tickDelta)
                    + 3.0F * WeaponAnimations.moveBlend(player, tickDelta);
            int gap = Math.round(open);
            int color = 0xFFFFFFFF;
            int shadow = 0x90000000;
            // four short ticks with a dark outline, plus the centre dot
            tick(context, cx - gap - 4, cy, cx - gap, cy + 1, color, shadow);
            tick(context, cx + gap, cy, cx + gap + 4, cy + 1, color, shadow);
            tick(context, cx, cy - gap - 4, cx + 1, cy - gap, color, shadow);
            tick(context, cx, cy + gap, cx + 1, cy + gap + 4, color, shadow);
            tick(context, cx, cy, cx + 1, cy + 1, color, shadow);
        } else if (!first && stack.isOf(HoodedStrangerMod.KNIFE)) {
            tick(context, cx, cy, cx + 1, cy + 1, 0xFFFFFFFF, 0x90000000);
        }
    }

    private static void tick(DrawContext context, int x1, int y1, int x2, int y2, int color, int shadow) {
        context.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1, shadow);
        context.fill(x1, y1, x2, y2, color);
    }
}
