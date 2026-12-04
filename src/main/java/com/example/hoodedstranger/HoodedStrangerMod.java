package com.example.hoodedstranger;

import com.example.hoodedstranger.entity.HoodedStrangerEntity;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public class HoodedStrangerMod implements ModInitializer {
    public static final String MOD_ID = "hoodedstranger";

    public static final EntityType<HoodedStrangerEntity> HOODED_STRANGER = Registry.register(
            Registries.ENTITY_TYPE,
            new Identifier(MOD_ID, "hooded_stranger"),
            FabricEntityTypeBuilder.<HoodedStrangerEntity>create(SpawnGroup.CREATURE, HoodedStrangerEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.95F))
                    .trackRangeChunks(8)
                    .build());

    public static final Item SPAWN_EGG = Registry.register(
            Registries.ITEM,
            new Identifier(MOD_ID, "hooded_stranger_spawn_egg"),
            new SpawnEggItem(HOODED_STRANGER, 0x24252B, 0xE4DDC4, new Item.Settings()));

    @Override
    public void onInitialize() {
        FabricDefaultAttributeRegistry.register(HOODED_STRANGER, HoodedStrangerEntity.createStrangerAttributes());
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.SPAWN_EGGS).register(entries -> entries.add(SPAWN_EGG));
    }
}
