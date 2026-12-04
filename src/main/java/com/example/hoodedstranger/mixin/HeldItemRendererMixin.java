package com.example.hoodedstranger.mixin;

import com.example.hoodedstranger.HoodedStrangerMod;
import com.example.hoodedstranger.client.FirstPersonWeaponRenderer;
import com.example.hoodedstranger.client.WeaponAnimations;
import com.example.hoodedstranger.item.GunItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"), cancellable = true)
    private void hoodedstranger$before(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand,
                                       float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
                                       VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        if (hand == Hand.MAIN_HAND && item.getItem() instanceof GunItem gun) {
            // Guns are drawn completely by the mod: gun, both arms, draw / recoil / reload animations.
            FirstPersonWeaponRenderer.renderGun((HeldItemRenderer) (Object) this, player, tickDelta, gun, item,
                    matrices, vertexConsumers, light);
            ci.cancel();
            return;
        }
        if (hand == Hand.MAIN_HAND && item.isOf(HoodedStrangerMod.KNIFE)) {
            // The knife is drawn completely by the mod too: arm, knife, draw / stab / sprint / walk animation.
            FirstPersonWeaponRenderer.renderKnife((HeldItemRenderer) (Object) this, player, tickDelta, item,
                    matrices, vertexConsumers, light);
            ci.cancel();
            return;
        }
        matrices.push();
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"))
    private void hoodedstranger$after(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand,
                                      float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
                                      VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        matrices.pop();
        if (hand == Hand.MAIN_HAND && WeaponAnimations.isWhistling(player)) {
            FirstPersonWeaponRenderer.renderWhistleArm(player, tickDelta, matrices, vertexConsumers, light);
        }
    }

    /** Without this a gun dips out of view after every right click. */
    @Inject(method = "resetEquipProgress", at = @At("HEAD"), cancellable = true)
    private void hoodedstranger$keepGunUp(Hand hand, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && client.player.getStackInHand(hand).getItem() instanceof GunItem) {
            ci.cancel();
        }
    }
}
