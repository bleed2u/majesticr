package com.example.hoodedstranger.client;

import com.example.hoodedstranger.HoodedStrangerMod;
import com.example.hoodedstranger.item.GunItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Client-side knife and gun animations for players, in third and first person.
 * Times are in ticks. The knife keyframes follow the stranger's own animations.
 */
public final class WeaponAnimations {
    private static final int NEVER = -100000;

    private static final class State {
        boolean knife;
        boolean swinging;
        int swingTicks;
        int drawStart = NEVER;
        int sheatheStart = NEVER;
        int stabStart = NEVER;
        int shotAt = NEVER;
        float shotStrength;
    }

    private static final Map<PlayerEntity, State> STATES = new WeakHashMap<>();
    private static float pendingPitch;
    private static float pendingYaw;

    // right arm: pitch, yaw, roll in degrees
    private static final float[] REST = {0, 0, 5};
    private static final float[] BACK = {40, 0, -24};
    private static final float[] SWING = {10, 0, 38};
    private static final float[] READY = {-62, -12, 6};
    private static final float[] WIND = {-18, 8, 18};
    private static final float[] HIT = {-102, -20, 0};

    private static final float[] DRAW_TIMES = {0, 7.6F, 9.6F, 14, 20};
    private static final float[][] DRAW_KEYS = {REST, BACK, BACK, SWING, READY};
    private static final float[] SHEATHE_TIMES = {0, 4, 9, 11, 16};
    private static final float[][] SHEATHE_KEYS = {READY, SWING, BACK, BACK, REST};
    private static final float[] STAB_TIMES = {0, 2.4F, 4.8F, 6.4F, 11};
    private static final float[][] STAB_KEYS = {READY, WIND, HIT, HIT, READY};

    private WeaponAnimations() {
    }

    // ------------------------------------------------------------ state

    public static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            STATES.clear();
            pendingPitch = 0;
            pendingYaw = 0;
            return;
        }
        if (client.isPaused()) {
            return;
        }
        for (PlayerEntity player : client.world.getPlayers()) {
            State state = STATES.computeIfAbsent(player, p -> new State());
            boolean knife = player.getMainHandStack().isOf(HoodedStrangerMod.KNIFE);
            if (knife && !state.knife) {
                state.drawStart = player.age;
                state.sheatheStart = NEVER;
                play(client, player, true);
            } else if (!knife && state.knife) {
                state.sheatheStart = player.age;
                state.stabStart = NEVER;
            }
            state.knife = knife;

            boolean newSwing = player.handSwinging && (!state.swinging || player.handSwingTicks < state.swingTicks);
            if (knife && newSwing) {
                state.stabStart = player.age;
                play(client, player, false);
            }
            state.swinging = player.handSwinging;
            state.swingTicks = player.handSwingTicks;
        }

        // Recoil: kick the camera up over a few ticks instead of all at once.
        float pitch = pendingPitch * 0.5F;
        float yaw = pendingYaw * 0.5F;
        pendingPitch -= pitch;
        pendingYaw -= yaw;
        if (Math.abs(pitch) > 0.001F || Math.abs(yaw) > 0.001F) {
            client.player.setPitch(MathHelper.clamp(client.player.getPitch() - pitch, -90.0F, 90.0F));
            client.player.setYaw(client.player.getYaw() + yaw);
        }
    }

    private static void play(MinecraftClient client, PlayerEntity player, boolean draw) {
        client.world.playSound(player.getX(), player.getY() + 1.2, player.getZ(),
                draw ? HoodedStrangerMod.KNIFE_DRAW : HoodedStrangerMod.KNIFE_SWING,
                SoundCategory.PLAYERS, 0.8F, 1.0F, false);
    }

    public static void onShot(LivingEntity user, GunItem gun) {
        if (!(user instanceof PlayerEntity player)) {
            return;
        }
        State state = STATES.computeIfAbsent(player, p -> new State());
        state.shotAt = player.age;
        state.shotStrength = gun.isAutomatic() ? 0.55F : 1.0F;
        if (player == MinecraftClient.getInstance().player) {
            pendingPitch += gun.getRecoil();
            pendingYaw += (player.getRandom().nextFloat() - 0.5F) * gun.getRecoil() * 0.7F;
        }
    }

    // ------------------------------------------------------------ helpers

    private static float smooth(float t) {
        t = MathHelper.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static float[] sample(float time, float[] times, float[][] keys) {
        for (int i = 1; i < times.length; i++) {
            if (time <= times[i]) {
                float k = smooth((time - times[i - 1]) / (times[i] - times[i - 1]));
                float[] out = new float[3];
                for (int j = 0; j < 3; j++) {
                    out[j] = MathHelper.lerp(k, keys[i - 1][j], keys[i][j]);
                }
                return out;
            }
        }
        return keys[keys.length - 1];
    }

    /** 1 right after a shot, fading to 0. */
    private static float kick(PlayerEntity player, State state, float tickDelta) {
        float since = player.age - state.shotAt + tickDelta;
        if (since < 0 || since > 6) {
            return 0;
        }
        return (1.0F - since / 6.0F) * state.shotStrength;
    }

    private static float reloadProgress(PlayerEntity player, ItemStack stack, GunItem gun, float tickDelta) {
        if (!GunItem.isReloading(stack)) {
            return 0;
        }
        float left = GunItem.getReloadEnd(stack) - player.getWorld().getTime() - tickDelta;
        return MathHelper.clamp(1.0F - left / gun.getReloadTicks(), 0.0F, 1.0F);
    }

    public static boolean isKnifeStillBehindBack(PlayerEntity player) {
        State state = STATES.get(player);
        return state != null && player.age - state.drawStart < 8;
    }

    // ------------------------------------------------------------ third person

    public static void poseArms(PlayerEntity player, ModelPart head, ModelPart rightArm, ModelPart leftArm,
                                float tickDelta) {
        State state = STATES.get(player);
        if (state == null) {
            return;
        }
        boolean leftHanded = player.getMainArm() == Arm.LEFT;
        ModelPart main = leftHanded ? leftArm : rightArm;
        ModelPart off = leftHanded ? rightArm : leftArm;
        float mirror = leftHanded ? -1.0F : 1.0F;
        ItemStack stack = player.getMainHandStack();

        if (stack.getItem() instanceof GunItem gun) {
            float recoil = kick(player, state, tickDelta);
            float reload = reloadProgress(player, stack, gun, tickDelta);
            if (reload > 0) {
                float busy = MathHelper.sin(reload * (float) Math.PI);
                main.pitch = -0.9F;
                main.yaw = -0.25F * mirror;
                off.pitch = -1.0F - 0.3F * busy * MathHelper.sin(reload * 25.0F);
                off.yaw = 0.65F * mirror;
                return;
            }
            main.pitch = -MathHelper.HALF_PI + head.pitch - 0.3F * recoil;
            main.yaw = head.yaw - 0.08F * mirror;
            main.roll = 0;
            if (gun.isAutomatic()) {
                off.pitch = -MathHelper.HALF_PI + head.pitch - 0.15F * recoil;
                off.yaw = head.yaw + 0.6F * mirror;
                off.roll = 0;
            }
            return;
        }

        float[] angles = null;
        float weight = 1.0F;
        if (state.knife) {
            float drawn = player.age - state.drawStart + tickDelta;
            float stab = player.age - state.stabStart + tickDelta;
            if (stab >= 0 && stab < 11) {
                angles = sample(stab, STAB_TIMES, STAB_KEYS);
            } else if (drawn < 20) {
                angles = sample(drawn, DRAW_TIMES, DRAW_KEYS);
                weight = smooth(drawn / 3.0F);
            } else {
                angles = READY;
            }
        } else {
            float sheathed = player.age - state.sheatheStart + tickDelta;
            if (sheathed >= 0 && sheathed < 16) {
                angles = sample(sheathed, SHEATHE_TIMES, SHEATHE_KEYS);
                weight = 1.0F - smooth((sheathed - 13.0F) / 3.0F);
            }
        }
        if (angles == null) {
            return;
        }
        main.pitch = MathHelper.lerp(weight, main.pitch, angles[0] * MathHelper.RADIANS_PER_DEGREE);
        main.yaw = MathHelper.lerp(weight, main.yaw, angles[1] * MathHelper.RADIANS_PER_DEGREE * mirror);
        main.roll = MathHelper.lerp(weight, main.roll, angles[2] * MathHelper.RADIANS_PER_DEGREE * mirror);
    }

    // ------------------------------------------------------------ first person

    public static void transformFirstPerson(PlayerEntity player, ItemStack stack, MatrixStack matrices,
                                            float tickDelta) {
        State state = STATES.get(player);
        if (state == null) {
            return;
        }
        float side = player.getMainArm() == Arm.LEFT ? -1.0F : 1.0F;

        if (stack.getItem() instanceof GunItem gun) {
            float recoil = kick(player, state, tickDelta);
            float reload = reloadProgress(player, stack, gun, tickDelta);
            float dip = reload > 0 ? smooth(Math.min(reload, 1.0F - reload) * 5.0F) : 0;
            matrices.translate(0.0F, 0.03F * recoil - 0.22F * dip, 0.16F * recoil);
            // rotate around the hand, not around the camera
            matrices.translate(0.56F * side, -0.5F, -0.72F);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(11.0F * recoil + 22.0F * dip));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(28.0F * dip * side));
            matrices.translate(-0.56F * side, 0.5F, 0.72F);
        } else if (stack.isOf(HoodedStrangerMod.KNIFE)) {
            float drawn = player.age - state.drawStart + tickDelta;
            float stab = player.age - state.stabStart + tickDelta;
            if (drawn < 20) {
                float away = 1.0F - smooth((drawn - 6.0F) / 12.0F);
                matrices.translate(0.35F * away * side, -0.8F * away, 0.2F * away);
            }
            if (stab >= 0 && stab < 11) {
                float wind = stab < 2.4F ? smooth(stab / 2.4F) : 1.0F - smooth((stab - 2.4F) / 2.0F);
                float thrust = stab < 4.8F ? smooth((stab - 2.4F) / 2.4F) : 1.0F - smooth((stab - 6.4F) / 4.6F);
                matrices.translate((0.08F * wind - 0.22F * thrust) * side, 0.05F * thrust,
                        0.18F * wind - 0.42F * thrust);
            }
        }
    }
}
