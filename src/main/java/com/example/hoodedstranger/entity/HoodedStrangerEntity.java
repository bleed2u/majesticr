package com.example.hoodedstranger.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Neutral mob. CALM -> (hit) -> DRAWING -> ARMED -> (target gone) -> SHEATHING -> CALM.
 */
public class HoodedStrangerEntity extends PathAwareEntity implements GeoEntity {
    public static final int CALM = 0;
    public static final int DRAWING = 1;
    public static final int ARMED = 2;
    public static final int SHEATHING = 3;

    // Durations in ticks. They match the lengths of the draw / sheathe animations.
    private static final int DRAW_TICKS = 20;
    private static final int SHEATHE_TICKS = 16;
    private static final int KNIFE_APPEARS_AT = 8;
    private static final int KNIFE_HIDES_AT = 10;
    private static final int FORGET_TICKS = 40;
    private static final double MAX_CHASE_DISTANCE = 32.0;

    private static final TrackedData<Integer> PHASE =
            DataTracker.registerData(HoodedStrangerEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private static final String PREFIX = "animation.hooded_stranger.";
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop(PREFIX + "idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop(PREFIX + "walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop(PREFIX + "run");
    private static final RawAnimation DRAW = RawAnimation.begin().thenPlayAndHold(PREFIX + "draw");
    private static final RawAnimation GUARD = RawAnimation.begin().thenLoop(PREFIX + "armed");
    private static final RawAnimation SHEATHE = RawAnimation.begin().thenPlayAndHold(PREFIX + "sheathe");
    private static final RawAnimation STAB = RawAnimation.begin().thenPlay(PREFIX + "stab");

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    private int phaseTimer;      // server: ticks left in DRAWING / SHEATHING
    private int lostTicks;       // server: ticks without a valid target while ARMED
    private int phaseStartAge;   // client: age at which the current phase began

    public HoodedStrangerEntity(EntityType<? extends HoodedStrangerEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 5;
    }

    public static DefaultAttributeContainer.Builder createStrangerAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 30.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.25)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 5.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(1, new KnifeAttackGoal(this));
        this.goalSelector.add(5, new WanderAroundFarGoal(this, 0.8));
        this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 8.0F));
        this.goalSelector.add(7, new LookAroundGoal(this));
        // Only retaliates. There is deliberately no goal that picks targets on its own.
        this.targetSelector.add(1, new RevengeGoal(this));
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        this.dataTracker.startTracking(PHASE, CALM);
    }

    public int getPhase() {
        return this.dataTracker.get(PHASE);
    }

    private void setPhase(int phase, int ticks) {
        this.dataTracker.set(PHASE, phase);
        this.phaseTimer = ticks;
        this.lostTicks = 0;
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (PHASE.equals(data)) {
            this.phaseStartAge = this.age;
        }
    }

    /** Client side: whether the knife bone should be drawn. */
    public boolean isKnifeVisible() {
        int inPhase = this.age - this.phaseStartAge;
        return switch (getPhase()) {
            case DRAWING -> inPhase >= KNIFE_APPEARS_AT;
            case ARMED -> true;
            case SHEATHING -> inPhase < KNIFE_HIDES_AT;
            default -> false;
        };
    }

    private boolean isValidEnemy(LivingEntity target) {
        if (target == null || !target.isAlive() || target.getWorld() != this.getWorld()) {
            return false;
        }
        if (target instanceof PlayerEntity player && (player.isCreative() || player.isSpectator())) {
            return false;
        }
        return this.squaredDistanceTo(target) <= MAX_CHASE_DISTANCE * MAX_CHASE_DISTANCE;
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        LivingEntity target = this.getTarget();
        boolean hasEnemy = isValidEnemy(target);

        switch (getPhase()) {
            case CALM -> {
                if (hasEnemy) {
                    startDrawing();
                }
            }
            case DRAWING -> {
                holdStill(target);
                if (!hasEnemy) {
                    startSheathing();
                } else if (--this.phaseTimer <= 0) {
                    setPhase(ARMED, 0);
                }
            }
            case ARMED -> {
                if (hasEnemy) {
                    this.lostTicks = 0;
                } else if (++this.lostTicks >= FORGET_TICKS) {
                    startSheathing();
                }
            }
            case SHEATHING -> {
                if (hasEnemy) {
                    startDrawing();
                } else {
                    holdStill(null);
                    if (--this.phaseTimer <= 0) {
                        setPhase(CALM, 0);
                    }
                }
            }
            default -> setPhase(CALM, 0);
        }
    }

    private void startDrawing() {
        setPhase(DRAWING, DRAW_TICKS);
        this.playSound(SoundEvents.ENTITY_PLAYER_ATTACK_WEAK, 1.0F, 0.7F);
    }

    private void startSheathing() {
        setPhase(SHEATHING, SHEATHE_TICKS);
        this.setTarget(null);
        this.setAttacker(null);
    }

    private void holdStill(LivingEntity lookAt) {
        this.getNavigation().stop();
        if (lookAt != null) {
            this.getLookControl().lookAt(lookAt, 30.0F, 30.0F);
        }
    }

    @Override
    public boolean tryAttack(Entity target) {
        this.triggerAnim("attack", "stab");
        this.playSound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 0.8F, 1.2F);
        return super.tryAttack(target);
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    // ---------------------------------------------------------------- GeckoLib

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Order matters: later controllers override earlier ones on the bones they animate.
        controllers.add(new AnimationController<>(this, "movement", 5, state -> {
            if (state.isMoving()) {
                return state.setAndContinue(getPhase() == ARMED ? RUN : WALK);
            }
            return state.setAndContinue(IDLE);
        }));

        controllers.add(new AnimationController<>(this, "knife", 3, state -> {
            return switch (getPhase()) {
                case DRAWING -> state.setAndContinue(DRAW);
                case ARMED -> state.setAndContinue(GUARD);
                case SHEATHING -> state.setAndContinue(SHEATHE);
                default -> {
                    state.getController().forceAnimationReset();
                    yield PlayState.STOP;
                }
            };
        }));

        controllers.add(new AnimationController<>(this, "attack", 0, state -> PlayState.STOP)
                .triggerableAnim("stab", STAB));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    // ---------------------------------------------------------------- AI

    /** Melee attack that only runs once the knife is out. */
    private static class KnifeAttackGoal extends MeleeAttackGoal {
        private final HoodedStrangerEntity stranger;

        KnifeAttackGoal(HoodedStrangerEntity stranger) {
            super(stranger, 1.3, true);
            this.stranger = stranger;
        }

        @Override
        public boolean canStart() {
            return this.stranger.getPhase() == ARMED && super.canStart();
        }

        @Override
        public boolean shouldContinue() {
            return this.stranger.getPhase() == ARMED && super.shouldContinue();
        }
    }
}
