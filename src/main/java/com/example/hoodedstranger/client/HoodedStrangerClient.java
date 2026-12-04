package com.example.hoodedstranger.client;

import com.example.hoodedstranger.HoodedStrangerMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class HoodedStrangerClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(HoodedStrangerMod.HOODED_STRANGER, HoodedStrangerRenderer::new);
    }
}
