package com.example.hoodedstranger;

import com.example.hoodedstranger.entity.BulletEntity;
import com.example.hoodedstranger.entity.HoodedStrangerEntity;
import com.example.hoodedstranger.item.GunItem;
import com.example.hoodedstranger.item.KnifeItem;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class HoodedStrangerMod implements ModInitializer {
    public static final String MOD_ID = "hoodedstranger";
    public static final Identifier RELOAD_PACKET = id("reload");
    /** Client -> server: the player pressed the whistle key. */
    public static final Identifier WHISTLE_PACKET = id("whistle");
    /** Server -> clients: this player (entity id) is whistling, start the animation. */
    public static final Identifier WHISTLE_ANIM_PACKET = id("whistle_anim");
    /** Client -> server: trigger pulled (target point under the crosshair, third person flag). */
    public static final Identifier SHOOT_PACKET = id("shoot");
    private static final int WHISTLE_COOLDOWN_TICKS = 70;
    private static final Map<UUID, Long> NEXT_SHOT = new HashMap<>();
    private static final Map<UUID, Long> LAST_WHISTLE = new HashMap<>();

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }

    private static SoundEvent sound(String name) {
        return Registry.register(Registries.SOUND_EVENT, id(name), SoundEvent.of(id(name)));
    }

    private static <T extends Item> T item(String name, T item) {
        return Registry.register(Registries.ITEM, id(name), item);
    }

    public static final SoundEvent REVOLVER_SHOT = sound("revolver_shot");
    public static final SoundEvent RIFLE_SHOT = sound("rifle_shot");
    public static final SoundEvent REVOLVER_RELOAD = sound("revolver_reload");
    public static final SoundEvent RIFLE_RELOAD = sound("rifle_reload");
    public static final SoundEvent EMPTY = sound("empty");
    public static final SoundEvent KNIFE_DRAW = sound("knife_draw");
    public static final SoundEvent KNIFE_SWING = sound("knife_swing");
    public static final SoundEvent KNIFE_HIT = sound("knife_hit");
    public static final SoundEvent WHISTLE = sound("whistle");
    public static final SoundEvent UI_TAB = sound("ui_tab");
    public static final SoundEvent UI_CONFIRM = sound("ui_confirm");
    public static final SoundEvent UI_BACK = sound("ui_back");
    public static final SoundEvent UI_MARKER = sound("ui_marker");
    public static final SoundEvent UI_OPEN = sound("ui_open");
    public static final SoundEvent UI_CLOSE = sound("ui_close");

    public static final EntityType<HoodedStrangerEntity> HOODED_STRANGER = Registry.register(
            Registries.ENTITY_TYPE,
            id("hooded_stranger"),
            FabricEntityTypeBuilder.<HoodedStrangerEntity>create(SpawnGroup.CREATURE, HoodedStrangerEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.95F))
                    .trackRangeChunks(8)
                    .build());

    public static final EntityType<BulletEntity> BULLET = Registry.register(
            Registries.ENTITY_TYPE,
            id("bullet"),
            FabricEntityTypeBuilder.<BulletEntity>create(SpawnGroup.MISC, BulletEntity::new)
                    .dimensions(EntityDimensions.fixed(0.1F, 0.1F))
                    .trackRangeChunks(8)
                    .trackedUpdateRate(20)
                    .build());

    public static final Item SPAWN_EGG = item("hooded_stranger_spawn_egg",
            new SpawnEggItem(HOODED_STRANGER, 0x24252B, 0xE4DDC4, new Item.Settings()));

    public static final Item KNIFE = item("knife", new KnifeItem(new Item.Settings()));
    public static final Item REVOLVER_AMMO = item("revolver_ammo", new Item(new Item.Settings()));
    public static final Item RIFLE_AMMO = item("rifle_ammo", new Item(new Item.Settings()));

    // damage, ticks between shots, magazine, reload ticks, bullet speed, spread, recoil (degrees), automatic
    public static final GunItem REVOLVER = item("revolver", new GunItem(new Item.Settings().maxCount(1),
            9.0F, 10, 6, 34, 3.5F, 0.6F, 6.0F, false, REVOLVER_AMMO, REVOLVER_SHOT, REVOLVER_RELOAD));
    public static final GunItem M4A4 = item("m4a4", new GunItem(new Item.Settings().maxCount(1),
            4.0F, 2, 30, 38, 3.6F, 1.8F, 1.3F, true, RIFLE_AMMO, RIFLE_SHOT, RIFLE_RELOAD));

    @Override
    public void onInitialize() {
        FabricDefaultAttributeRegistry.register(HOODED_STRANGER, HoodedStrangerEntity.createStrangerAttributes());

        ItemGroupEvents.modifyEntriesEvent(ItemGroups.SPAWN_EGGS).register(entries -> entries.add(SPAWN_EGG));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> {
            entries.add(KNIFE);
            entries.add(REVOLVER);
            entries.add(M4A4);
            entries.add(REVOLVER_AMMO);
            entries.add(RIFLE_AMMO);
        });

        ServerPlayNetworking.registerGlobalReceiver(RELOAD_PACKET, (server, player, handler, buf, sender) ->
                server.execute(() -> {
                    ItemStack stack = player.getMainHandStack();
                    if (stack.getItem() instanceof GunItem gun) {
                        gun.startReload(player, stack);
                    }
                }));

        ServerPlayNetworking.registerGlobalReceiver(SHOOT_PACKET, (server, player, handler, buf, sender) -> {
            Vec3d target = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            boolean thirdPerson = buf.readBoolean();
            server.execute(() -> shoot(player, target, thirdPerson));
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            NEXT_SHOT.remove(handler.player.getUuid());
            LAST_WHISTLE.remove(handler.player.getUuid());
        });

        ServerPlayNetworking.registerGlobalReceiver(WHISTLE_PACKET, (server, player, handler, buf, sender) ->
                server.execute(() -> whistle(player)));
    }

    /** Server side of the trigger: the fire rate is enforced here, the client only sends "I am pulling it". */
    private static void shoot(ServerPlayerEntity player, Vec3d target, boolean thirdPerson) {
        if (player.isSpectator() || !player.isAlive()) {
            return;
        }
        ItemStack stack = player.getMainHandStack();
        if (!(stack.getItem() instanceof GunItem gun)) {
            return;
        }
        long now = player.getWorld().getTime();
        Long next = NEXT_SHOT.get(player.getUuid());
        if (next != null && now < next) {
            return;
        }
        if (gun.tryShoot(player, stack, target, thirdPerson)) {
            NEXT_SHOT.put(player.getUuid(), now + gun.getFireInterval());
        }
    }

    /** Server side of the whistle: sound for everybody nearby, and the animation for everyone who can see the player. */
    private static void whistle(ServerPlayerEntity player) {
        if (player.isSpectator() || !player.isAlive()) {
            return;
        }
        long now = player.getWorld().getTime();
        Long last = LAST_WHISTLE.get(player.getUuid());
        if (last != null && now - last < WHISTLE_COOLDOWN_TICKS) {
            return;
        }
        LAST_WHISTLE.put(player.getUuid(), now);

        player.getWorld().playSound(null, player.getX(), player.getEyeY(), player.getZ(), WHISTLE,
                SoundCategory.PLAYERS, 2.0F, 1.0F);

        Set<ServerPlayerEntity> viewers = new HashSet<>(PlayerLookup.tracking(player));
        viewers.add(player);
        for (ServerPlayerEntity viewer : viewers) {
            PacketByteBuf buf = PacketByteBufs.create();
            buf.writeInt(player.getId());
            ServerPlayNetworking.send(viewer, WHISTLE_ANIM_PACKET, buf);
        }
    }
}
