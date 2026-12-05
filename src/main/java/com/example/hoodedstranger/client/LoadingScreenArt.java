package com.example.hoodedstranger.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

import java.io.InputStream;
import java.nio.file.Files;

/**
 * Everything dark and pink: the start-up loading screen, the world loading / saving screens and the logo used in the
 * menus. The text of the start-up screen is a PNG, not a font: while the game is still loading its resources the
 * fonts are not ready yet and any text would be drawn as empty boxes.
 */
public final class LoadingScreenArt {
    private static final int PINK = 0xFF2D6E;
    private static final int BACKGROUND = 0x121212;

    private static final class Art {
        final Identifier id;
        final NativeImageBackedTexture texture;
        final int width;
        final int height;

        Art(String name) throws Exception {
            id = new Identifier("hoodedstranger", "loading_" + name);
            try (InputStream in = Files.newInputStream(FabricLoader.getInstance().getModContainer("hoodedstranger")
                    .orElseThrow().findPath("assets/hoodedstranger/loading/" + name + ".png").orElseThrow())) {
                NativeImage image = NativeImage.read(in);
                width = image.getWidth();
                height = image.getHeight();
                texture = new NativeImageBackedTexture(image);
            }
            texture.setFilter(true, false);
        }
    }

    private static Art logo;
    private static Art disclaimer;
    private static boolean failed;

    private LoadingScreenArt() {
    }

    private static int col(int rgb, float alpha) {
        return ((int) (MathHelper.clamp(alpha, 0.0F, 1.0F) * 255.0F) << 24) | (rgb & 0xFFFFFF);
    }

    private static Art load(String name) {
        try {
            Art art = new Art(name);
            return art;
        } catch (Exception e) {
            failed = true;
            return null;
        }
    }

    /** Draws a picture scaled to the given width; returns its drawn height. */
    private static int blit(DrawContext c, Art art, int x, int y, int width, float alpha) {
        int height = Math.round(width * art.height / (float) art.width);
        // registered again on every frame: the texture manager may have dropped it while resources reloaded
        MinecraftClient.getInstance().getTextureManager().registerTexture(art.id, art.texture);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, MathHelper.clamp(alpha, 0.0F, 1.0F));
        c.drawTexture(art.id, x, y, width, height, 0.0F, 0.0F, art.width, art.height, art.width, art.height);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        return height;
    }

    private static Art logoArt() {
        if (logo == null && !failed) {
            logo = load("logo");
        }
        return logo;
    }

    /** Height / width of the logo picture. */
    public static float logoAspect() {
        Art art = logoArt();
        return art == null ? 0.18F : art.height / (float) art.width;
    }

    /** The "Majesticraft" logo (white letters, pink dot on the "i") with the given height; returns its width. */
    public static int drawLogo(DrawContext c, int x, int y, int height, float fade) {
        Art art = logoArt();
        if (art == null) {
            return 0;
        }
        int width = Math.round(height * art.width / (float) art.height);
        try {
            blit(c, art, x, y, width, fade);
        } catch (RuntimeException e) {
            logo = null;                                           // re-created on the next frame
        }
        return width;
    }

    // ------------------------------------------------------------ start-up screen

    public static void draw(DrawContext c, float progress, float fade) {
        if (fade < 0.02F) {
            return;
        }
        int w = c.getScaledWindowWidth();
        int h = c.getScaledWindowHeight();
        c.fill(0, 0, w, h, col(BACKGROUND, fade));
        if (disclaimer == null && !failed) {
            disclaimer = load("disclaimer");
        }
        Art lg = logoArt();
        Art ds = disclaimer;
        int cx = w / 2;
        int logoW = (int) Math.min(w * 0.30F, 330.0F);
        int logoH = lg == null ? 0 : Math.round(logoW * lg.height / (float) lg.width);
        int discW = (int) Math.min(w * 0.50F, 330.0F);
        int discH = ds == null ? 0 : Math.round(discW * ds.height / (float) ds.width);
        int total = logoH + 18 + discH + 22 + 4;
        int y = h / 2 - total / 2;
        try {
            if (lg != null) {
                blit(c, lg, cx - logoW / 2, y, logoW, fade);
            }
            y += logoH + 18;
            if (ds != null) {
                blit(c, ds, cx - discW / 2, y, discW, fade);
            }
        } catch (RuntimeException e) {
            logo = null;
            disclaimer = null;
        }
        y += discH + 22;
        bar(c, cx, y, (int) Math.min(w * 0.5F, 280.0F), MathHelper.clamp(progress, 0.0F, 1.0F), fade);
    }

    private static void bar(DrawContext c, int cx, int y, int width, float progress, float fade) {
        int x0 = cx - width / 2;
        c.fill(x0, y, x0 + width, y + 4, col(0x2B2B2B, fade));
        c.fill(x0, y, x0 + Math.round(width * progress), y + 4, col(PINK, fade));
    }

    // ------------------------------------------------------------ loading / saving a world

    /** Same look for the screens that load, save or connect: logo, a line of text and a running pink bar. */
    public static void drawWorld(DrawContext c, Text label, Text hint) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int w = c.getScaledWindowWidth();
        int h = c.getScaledWindowHeight();
        c.fill(0, 0, w, h, 0xFF000000 | BACKGROUND);
        int cx = w / 2;
        int logoH = (int) Math.min(w * 0.30F, 330.0F) * 18 / 100;
        logoH = Math.max(24, (int) (Math.min(w * 0.30F, 330.0F) * logoAspect()));
        int y = h / 2 - (logoH + 14 + 11 + 14 + 4) / 2;
        int logoW = Math.round(logoH / logoAspect());
        drawLogo(c, cx - logoW / 2, y, logoH, 1.0F);
        y += logoH + 14;
        c.drawCenteredTextWithShadow(mc.textRenderer, label, cx, y, 0xFF8A8A8A);
        y += 11 + 14;
        int width = (int) Math.min(w * 0.5F, 280.0F);
        int x0 = cx - width / 2;
        c.fill(x0, y, x0 + width, y + 4, 0xFF2B2B2B);
        float t = (Util.getMeasuringTimeMs() % 1400L) / 1400.0F;       // a running segment
        int seg = width / 4;
        int sx = x0 + Math.round((width + seg) * t) - seg;
        c.fill(Math.max(x0, sx), y, Math.min(x0 + width, sx + seg), y + 4, 0xFF000000 | PINK);
        if (hint != null) {
            c.drawCenteredTextWithShadow(mc.textRenderer, hint, cx, y + 16, 0xFF5E5E5E);
        }
    }
}
