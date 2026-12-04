package com.example.hoodedstranger.client;

import com.example.hoodedstranger.entity.HoodedStrangerEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.block.BlockState;
import net.minecraft.block.MapColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;

/**
 * Rectangular top-down minimap (GTA V style: it turns with the player, "N" shows north, blips for enemies).
 * The terrain is sampled from the loaded chunks into a 128x128 texture, a few rows per tick, and swapped in when a
 * full pass is done, so it is cheap and never shows half-updated frames.
 */
public final class MiniMap {
    private static final int TEX = 128;
    private static final int ROWS_PER_TICK = 8;
    private static final Identifier TEXTURE_ID = new Identifier("hoodedstranger", "minimap");

    /** Gui pixels per block. */
    public static float zoom = 1.0F;

    private static NativeImageBackedTexture texture;
    private static final int[] back = new int[TEX * TEX];
    private static final int[] heights = new int[TEX * TEX];
    private static int backX;
    private static int backZ;
    private static int shownX;
    private static int shownZ;
    private static int row;
    private static boolean ready;
    private static RegistryKey<World> dimension;

    private MiniMap() {
    }

    // ------------------------------------------------------------ sampling (every tick)

    public static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        ClientPlayerEntity player = client.player;
        if (world == null || player == null) {
            ready = false;
            row = 0;
            dimension = null;
            return;
        }
        if (dimension != world.getRegistryKey()) {
            dimension = world.getRegistryKey();
            ready = false;
            row = 0;
        }
        if (texture == null) {
            texture = new NativeImageBackedTexture(TEX, TEX, true);
            texture.setFilter(true, false);
            client.getTextureManager().registerTexture(TEXTURE_ID, texture);
        }
        if (row == 0) {
            backX = player.getBlockX() - TEX / 2;
            backZ = player.getBlockZ() - TEX / 2;
        }
        int playerY = player.getBlockY();
        for (int i = 0; i < ROWS_PER_TICK && row < TEX; i++, row++) {
            scanRow(world, row, playerY);
        }
        if (row >= TEX) {
            NativeImage image = texture.getImage();
            if (image != null) {
                for (int r = 0; r < TEX; r++) {
                    for (int c = 0; c < TEX; c++) {
                        image.setColor(c, r, back[r * TEX + c]);   // ABGR, same as what scanRow writes
                    }
                }
                texture.upload();
                shownX = backX;
                shownZ = backZ;
                ready = true;
            }
            row = 0;
        }
    }

    private static void scanRow(ClientWorld world, int r, int playerY) {
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int z = backZ + r;
        int lastChunkX = Integer.MIN_VALUE;
        Chunk chunk = null;
        boolean ceiling = world.getDimension().hasCeiling();
        int minY = world.getBottomY();
        for (int c = 0; c < TEX; c++) {
            int x = backX + c;
            int idx = r * TEX + c;
            int chunkX = x >> 4;
            if (chunkX != lastChunkX) {
                chunk = world.getChunk(chunkX, z >> 4, ChunkStatus.FULL, false);
                lastChunkX = chunkX;
            }
            if (chunk == null) {
                back[idx] = 0;
                heights[idx] = 0;
                continue;
            }
            int top = chunk.sampleHeightmap(Heightmap.Type.MOTION_BLOCKING, x, z);
            int startY = ceiling ? Math.min(top + 2, playerY + 6) : top + 2;
            int waterDepth = 0;
            int surfaceY = Integer.MIN_VALUE;
            MapColor found = null;
            int foundY = startY;
            for (int y = startY, steps = 0; y >= minY && steps < 48; y--, steps++) {
                pos.set(x, y, z);
                BlockState state = chunk.getBlockState(pos);
                if (state.isAir()) {
                    continue;
                }
                if (state.getFluidState().isIn(FluidTags.WATER)) {
                    if (surfaceY == Integer.MIN_VALUE) {
                        surfaceY = y;
                    }
                    waterDepth++;
                    continue;
                }
                MapColor color = state.getMapColor(world, pos);
                if (color == MapColor.CLEAR) {
                    continue;
                }
                found = color;
                foundY = y;
                break;
            }
            int h = waterDepth > 0 ? surfaceY : foundY;
            heights[idx] = h;
            if (found == null && waterDepth == 0) {
                back[idx] = 0;
                continue;
            }
            // relief shading from the height difference to the north and west neighbours
            float diff = 0.0F;
            if (r > 0 && c > 0 && waterDepth == 0) {
                diff = ((h - heights[idx - TEX]) + (h - heights[idx - 1])) * 0.5F;
            }
            float shade = MathHelper.clamp(0.90F + diff * 0.08F, 0.62F, 1.18F);
            int rgb;
            if (waterDepth > 0) {
                int water = MapColor.WATER_BLUE.color;
                float mix = MathHelper.clamp(0.40F + waterDepth * 0.07F, 0.40F, 0.92F);
                int floor = found == null ? water : found.color;
                rgb = mixRgb(scale(floor, 0.65F), scale(water, 0.78F), mix);
            } else {
                rgb = scale(found.color, shade);
            }
            back[idx] = 0xFF000000 | ((rgb & 0xFF) << 16) | (rgb & 0xFF00) | ((rgb >> 16) & 0xFF);   // RGB -> ABGR
        }
    }

    private static int scale(int rgb, float f) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * f));
        int g = Math.min(255, (int) (((rgb >> 8) & 255) * f));
        int b = Math.min(255, (int) ((rgb & 255) * f));
        return (r << 16) | (g << 8) | b;
    }

    private static int mixRgb(int a, int b, float t) {
        int r = (int) MathHelper.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) MathHelper.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) MathHelper.lerp(t, a & 255, b & 255);
        return (r << 16) | (g << 8) | bl;
    }

    // ------------------------------------------------------------ drawing

    public static void render(DrawContext context, MinecraftClient client, int x, int y, int w, int h,
                              float tickDelta) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }
        // frame
        context.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xFF0B0C0E);
        context.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF8A8F98);
        context.fill(x, y, x + w, y + h, 0xFF1A222C);

        float px = (float) MathHelper.lerp(tickDelta, player.prevX, player.getX());
        float pz = (float) MathHelper.lerp(tickDelta, player.prevZ, player.getZ());
        float yaw = player.getYaw(tickDelta);
        float phi = -(yaw + 180.0F);                       // rotation that puts "forward" at the top, degrees
        float rad = phi * MathHelper.RADIANS_PER_DEGREE;
        float cos = MathHelper.cos(rad);
        float sin = MathHelper.sin(rad);
        float cx = x + w / 2.0F;
        float cy = y + h / 2.0F;

        context.enableScissor(x, y, x + w, y + h);

        if (ready && texture != null) {
            float tx = px - shownX;                        // player position inside the texture, in texels
            float tz = pz - shownZ;
            MatrixStack m = context.getMatrices();
            m.push();
            m.translate(cx, cy, 0.0F);
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(phi));
            m.scale(zoom, zoom, 1.0F);
            m.translate(-tx, -tz, 0.0F);
            RenderSystem.enableBlend();
            context.drawTexture(TEXTURE_ID, 0, 0, 0.0F, 0.0F, TEX, TEX, TEX, TEX);
            m.pop();
        }

        // blips: hostile mobs red, strangers orange, other players blue
        int drawn = 0;
        for (Entity entity : client.world.getEntities()) {
            if (entity == player || drawn > 80) {
                continue;
            }
            int color;
            if (entity instanceof HostileEntity) {
                color = 0xFFE53935;
            } else if (entity instanceof HoodedStrangerEntity) {
                color = 0xFFFFA000;
            } else if (entity instanceof PlayerEntity) {
                color = 0xFF42A5F5;
            } else {
                continue;
            }
            float rx = (float) (MathHelper.lerp(tickDelta, entity.prevX, entity.getX()) - px);
            float rz = (float) (MathHelper.lerp(tickDelta, entity.prevZ, entity.getZ()) - pz);
            float sx = (rx * cos - rz * sin) * zoom;
            float sy = (rx * sin + rz * cos) * zoom;
            if (Math.abs(sx) > w / 2.0F - 2 || Math.abs(sy) > h / 2.0F - 2) {
                continue;
            }
            int bx = Math.round(cx + sx);
            int by = Math.round(cy + sy);
            context.fill(bx - 2, by - 2, bx + 3, by + 3, 0xFF000000);
            context.fill(bx - 1, by - 1, bx + 2, by + 2, color);
            drawn++;
        }

        // player arrow (always points up)
        int ax = Math.round(cx);
        int ay = Math.round(cy);
        for (int i = 0; i < 7; i++) {
            int half = i / 2 + 1;
            context.fill(ax - half - 1, ay - 5 + i, ax + half + 2, ay - 4 + i, 0xFF000000);
        }
        for (int i = 0; i < 7; i++) {
            int half = i / 2;
            context.fill(ax - half, ay - 5 + i, ax + half + 1, ay - 4 + i, 0xFFFFFFFF);
        }

        // north marker on the edge
        float nx = sin;
        float ny = -cos;
        float limit = Math.min((w / 2.0F - 7.0F) / Math.max(Math.abs(nx), 0.001F),
                (h / 2.0F - 7.0F) / Math.max(Math.abs(ny), 0.001F));
        context.drawCenteredTextWithShadow(client.textRenderer, "N", Math.round(cx + nx * limit),
                Math.round(cy + ny * limit) - 4, 0xFFFFFF);

        context.disableScissor();
    }
}
