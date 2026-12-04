package com.example.hoodedstranger.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Body animation layer for every player: smooth walk / run taken from the Hooded Stranger mob (see {@link MobGait}),
 * plus jump, fall, treading water, swimming and ladder climbing. Everything is blended with weights that change a
 * little every tick, so there are no sudden pose changes. Runs before the weapon poses, which may override the arms.
 */
public final class LocomotionAnimator {
    private static final float RAD = MathHelper.RADIANS_PER_DEGREE;

    private static final class S {
        float fall, prevFall;
        float rise, prevRise;
        float climb, prevClimb;
        float tread, prevTread;
        float swim, prevSwim;
        double climbPhase, prevClimbPhase;
        double waterPhase, prevWaterPhase;
    }

    private static final double WRAP = Math.PI * 2.0 * 500.0;
    private static final Map<PlayerEntity, S> STATES = new WeakHashMap<>();

    private LocomotionAnimator() {
    }

    // ------------------------------------------------------------ state

    public static void tick(MinecraftClient client) {
        if (client.world == null) {
            STATES.clear();
            return;
        }
        if (client.isPaused()) {
            return;
        }
        for (PlayerEntity player : client.world.getPlayers()) {
            S s = STATES.computeIfAbsent(player, p -> new S());
            double vy = player.getY() - player.prevY;
            double dx = player.getX() - player.prevX;
            double dz = player.getZ() - player.prevZ;
            float horizontal = (float) Math.sqrt(dx * dx + dz * dz);

            boolean water = player.isTouchingWater();
            boolean swimming = player.isSwimming();
            boolean climbing = player.isClimbing() && (!player.isOnGround() || Math.abs(vy) > 0.02);
            boolean flying = player.getAbilities().flying || player.isFallFlying();
            boolean airborne = !player.isOnGround() && !water && !climbing && !flying && !player.hasVehicle();

            float fallTarget = airborne ? MathHelper.clamp((float) (-vy - 0.35) / 0.30F, 0.0F, 1.0F) : 0.0F;
            float riseTarget = airborne ? MathHelper.clamp((float) vy / 0.35F, 0.0F, 1.0F) : 0.0F;
            float climbTarget = climbing ? 1.0F : 0.0F;
            float treadTarget = water && !swimming && !player.isOnGround() && !climbing ? 1.0F : 0.0F;
            float swimTarget = swimming ? 1.0F : 0.0F;

            s.prevFall = s.fall;
            s.prevRise = s.rise;
            s.prevClimb = s.climb;
            s.prevTread = s.tread;
            s.prevSwim = s.swim;
            s.fall += (fallTarget - s.fall) * 0.30F;
            s.rise += (riseTarget - s.rise) * 0.35F;
            s.climb += (climbTarget - s.climb) * 0.35F;
            s.tread += (treadTarget - s.tread) * 0.25F;
            s.swim += (swimTarget - s.swim) * 0.25F;

            s.prevClimbPhase = s.climbPhase;
            s.prevWaterPhase = s.waterPhase;
            if (climbing) {
                s.climbPhase += vy * 5.0;          // one full stride every ~1.25 blocks, backwards when going down
            }
            s.waterPhase += 0.16 + horizontal * 2.2;
            if (Math.abs(s.climbPhase) > WRAP) {
                s.climbPhase %= WRAP;
                s.prevClimbPhase = s.climbPhase;
            }
            if (s.waterPhase > WRAP) {
                s.waterPhase -= WRAP;
                s.prevWaterPhase -= WRAP;
            }
        }
    }

    // ------------------------------------------------------------ pose

    private static float lerpPhase(double prev, double cur, float td) {
        return (float) (prev + (cur - prev) * td);
    }

    private static void toward(ModelPart part, float pitch, float roll, float weight) {
        part.pitch = MathHelper.lerp(weight, part.pitch, pitch);
        part.roll = MathHelper.lerp(weight, part.roll, roll);
    }

    /**
     * @param rightArmFactor how much the walk swing may touch this arm: 1 empty hand, 0.5 holding an item, 0 for poses
     *                       that own the arm (bow, shield, crossbow, ...)
     */
    public static void apply(PlayerEntity player, ModelPart body, ModelPart rightArm, ModelPart leftArm,
                             ModelPart rightLeg, ModelPart leftLeg, float rightArmFactor, float leftArmFactor,
                             float limbAngle, float limbDistance, float td, boolean sneaking) {
        S s = STATES.get(player);
        if (s == null || player.hasVehicle() || player.isFallFlying() || player.isSleeping()) {
            return;
        }
        float fall = MathHelper.lerp(td, s.prevFall, s.fall);
        float rise = MathHelper.lerp(td, s.prevRise, s.rise);
        float climb = MathHelper.lerp(td, s.prevClimb, s.climb);
        float tread = MathHelper.lerp(td, s.prevTread, s.tread);
        float swim = MathHelper.lerp(td, s.prevSwim, s.swim);
        boolean crawling = player.getPose() == EntityPose.SWIMMING;
        boolean rArm = rightArmFactor > 0.0F;
        boolean lArm = leftArmFactor > 0.0F;
        float time = player.age + td;

        // ---- walk / run from the mob ----
        float other = Math.max(Math.max(fall, rise), Math.max(Math.max(climb, tread), swim));
        float gait = 1.0F - MathHelper.clamp(other * 1.5F, 0.0F, 1.0F);
        if (!sneaking && !crawling && limbDistance > 0.001F && gait > 0.01F) {
            float amp = MathHelper.clamp(limbDistance / 0.85F, 0.0F, 1.2F);
            float run = WeaponAnimations.sprintBlend(player, td);
            // vanilla's right leg is forward at cycle 0.5, the mob's at 0.25: shift so the feet land in step
            float f = limbAngle * 0.6662F / MathHelper.TAU - 0.25F;
            float rl = MathHelper.lerp(run, MobGait.degrees("walk", "right_leg", f), MobGait.degrees("run", "right_leg", f));
            float ll = MathHelper.lerp(run, MobGait.degrees("walk", "left_leg", f), MobGait.degrees("run", "left_leg", f));
            float ra = MathHelper.lerp(run, MobGait.degrees("walk", "right_arm", f), MobGait.degrees("run", "right_arm", f));
            float la = MathHelper.lerp(run, MobGait.degrees("walk", "left_arm", f), MobGait.degrees("run", "left_arm", f));
            float lean = MathHelper.lerp(run, MobGait.degrees("walk", "body", f), MobGait.degrees("run", "body", f)) * RAD;

            float phase = limbAngle * 0.6662F;
            float vanillaRightLeg = MathHelper.cos(phase) * 1.4F * limbDistance;
            float vanillaLeftLeg = MathHelper.cos(phase + MathHelper.PI) * 1.4F * limbDistance;
            float vanillaRightArm = MathHelper.cos(phase + MathHelper.PI) * 2.0F * limbDistance * 0.5F;
            float vanillaLeftArm = MathHelper.cos(phase) * 2.0F * limbDistance * 0.5F;

            rightLeg.pitch += gait * (rl * RAD * amp - vanillaRightLeg);
            leftLeg.pitch += gait * (ll * RAD * amp - vanillaLeftLeg);
            if (rArm) {
                rightArm.pitch += rightArmFactor * gait * (ra * RAD * amp - vanillaRightArm);
            }
            if (lArm) {
                leftArm.pitch += leftArmFactor * gait * (la * RAD * amp - vanillaLeftArm);
            }
            // forward lean while running; the hips move forward with the torso so the legs stay attached
            float bodyLean = lean * amp * gait;
            body.pitch += bodyLean;
            float hips = MathHelper.sin(bodyLean) * 10.0F;
            rightLeg.pivotZ += hips;
            leftLeg.pivotZ += hips;
        }

        // ---- jump (rising) ----
        if (rise > 0.01F && !crawling) {
            if (rArm) {
                toward(rightArm, -0.55F, 0.25F, rise);
            }
            if (lArm) {
                toward(leftArm, -0.40F, -0.25F, rise);
            }
            toward(rightLeg, 0.25F, 0.05F, rise);
            toward(leftLeg, -0.55F, -0.05F, rise);
        }

        // ---- fall: arms out and up, legs apart and slightly bent forward/back ----
        if (fall > 0.01F && !crawling) {
            float flutter = 0.12F * MathHelper.sin(time * 0.9F);
            if (rArm) {
                toward(rightArm, -0.25F + flutter, 1.30F + flutter, fall);
            }
            if (lArm) {
                toward(leftArm, -0.25F - flutter, -1.30F - flutter, fall);
            }
            toward(rightLeg, 0.18F + 0.05F * flutter, 0.14F, fall);
            toward(leftLeg, -0.12F - 0.05F * flutter, -0.14F, fall);
        }

        // ---- ladder / vines / scaffolding: reach up with alternating hands, step with alternating feet ----
        if (climb > 0.01F && !crawling) {
            float p = lerpPhase(s.prevClimbPhase, s.climbPhase, td);
            if (rArm) {
                toward(rightArm, -2.55F + 0.55F * MathHelper.sin(p), 0.12F, climb);
            }
            if (lArm) {
                toward(leftArm, -2.55F + 0.55F * MathHelper.sin(p + MathHelper.PI), -0.12F, climb);
            }
            toward(rightLeg, -0.45F + 0.45F * MathHelper.sin(p + MathHelper.PI), 0.05F, climb);
            toward(leftLeg, -0.45F + 0.45F * MathHelper.sin(p), -0.05F, climb);
            body.pitch += 0.08F * climb;
        }

        // ---- treading water: scull with the arms, bicycle with the legs ----
        if (tread > 0.01F && !crawling) {
            float w = lerpPhase(s.prevWaterPhase, s.waterPhase, td);
            if (rArm) {
                toward(rightArm, -0.65F + 0.35F * MathHelper.sin(w), 0.85F + 0.25F * MathHelper.sin(w + 1.57F), tread);
            }
            if (lArm) {
                toward(leftArm, -0.65F + 0.35F * MathHelper.sin(w + MathHelper.PI),
                        -0.85F - 0.25F * MathHelper.sin(w + MathHelper.PI + 1.57F), tread);
            }
            toward(rightLeg, 0.60F * MathHelper.sin(w * 1.3F), 0.06F, tread);
            toward(leftLeg, 0.60F * MathHelper.sin(w * 1.3F + MathHelper.PI), -0.06F, tread);
        }

        // ---- swimming (crawl stroke): smooth flutter kick; the arm stroke is vanilla's ----
        if (swim > 0.01F) {
            float w = lerpPhase(s.prevWaterPhase, s.waterPhase, td);
            rightLeg.pitch = MathHelper.lerp(swim, rightLeg.pitch, 0.50F * MathHelper.sin(w * 2.0F));
            leftLeg.pitch = MathHelper.lerp(swim, leftLeg.pitch, 0.50F * MathHelper.sin(w * 2.0F + MathHelper.PI));
            rightLeg.roll = MathHelper.lerp(swim, rightLeg.roll, 0.04F);
            leftLeg.roll = MathHelper.lerp(swim, leftLeg.roll, -0.04F);
        }
    }
}
