package com.example.hoodedstranger.client;

import com.example.hoodedstranger.HoodedStrangerMod;
import com.example.hoodedstranger.entity.HoodedStrangerEntity;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

public class HoodedStrangerModel extends DefaultedEntityGeoModel<HoodedStrangerEntity> {
    public HoodedStrangerModel() {
        // "true" makes the "head" bone follow where the mob is looking.
        super(new Identifier(HoodedStrangerMod.MOD_ID, "hooded_stranger"), true);
    }

    @Override
    public void setCustomAnimations(HoodedStrangerEntity entity, long instanceId,
                                    AnimationState<HoodedStrangerEntity> state) {
        super.setCustomAnimations(entity, instanceId, state);
        CoreGeoBone knife = getAnimationProcessor().getBone("knife");
        if (knife != null) {
            knife.setHidden(!entity.isKnifeVisible());
        }
    }
}
