package com.example.hoodedstranger.client;

import com.example.hoodedstranger.entity.HoodedStrangerEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class HoodedStrangerRenderer extends GeoEntityRenderer<HoodedStrangerEntity> {
    public HoodedStrangerRenderer(EntityRendererFactory.Context context) {
        super(context, new HoodedStrangerModel());
        this.shadowRadius = 0.5F;
        // The model is about 36 pixels tall; scale it to the height of the hitbox.
        withScale(0.88F);
    }
}
