package com.example.hoodedstranger.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;

/** The loading screen: dark background, "Majesticraft" logo with a pink dot, a disclaimer and a pink progress bar. */
public final class LoadingScreenArt {
    private static final int PINK = 0xFF2D6E;
    private static final int BACKGROUND = 0x121212;

    private LoadingScreenArt() {
    }

    private static int col(int rgb, float alpha) {
        return ((int) (MathHelper.clamp(alpha, 0.0F, 1.0F) * 255.0F) << 24) | (rgb & 0xFFFFFF);
    }

    /** Width of the "Majesticraft" logo in text units (multiply by the scale). */
    public static int logoWidth(TextRenderer tr) {
        return tr.getWidth(Text.literal("Majest").formatted(Formatting.BOLD, Formatting.ITALIC)) + 3
                + tr.getWidth(Text.literal("craft").formatted(Formatting.BOLD, Formatting.ITALIC));
    }

    /** The "Majesticraft" logo: bold italic text, the "i" is drawn by hand so that its dot can be pink. */
    public static void drawLogo(DrawContext c, TextRenderer tr, float x, float y, float scale, float fade) {
        Text first = Text.literal("Majest").formatted(Formatting.BOLD, Formatting.ITALIC);
        Text last = Text.literal("craft").formatted(Formatting.BOLD, Formatting.ITALIC);
        int w1 = tr.getWidth(first);
        MatrixStack m = c.getMatrices();
        m.push();
        m.translate(x, y, 0.0F);
        m.scale(scale, scale, 1.0F);
        c.drawTextWithShadow(tr, first, 0, 0, col(0xFFFFFF, fade));
        c.drawTextWithShadow(tr, last, w1 + 3, 0, col(0xFFFFFF, fade));
        c.fill(w1 + 2, 3, w1 + 4, 5, col(0xFFFFFF, fade));          // stem of the "i" (slanted like the italic text)
        c.fill(w1 + 1, 5, w1 + 3, 8, col(0xFFFFFF, fade));
        c.fill(w1 + 2, 0, w1 + 4, 2, col(PINK, fade));              // the pink dot
        m.pop();
    }

    public static void draw(DrawContext c, float progress, float fade) {
        if (fade < 0.02F) {
            return;
        }
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        int w = c.getScaledWindowWidth();
        int h = c.getScaledWindowHeight();
        c.fill(0, 0, w, h, col(BACKGROUND, fade));

        int total = logoWidth(tr);
        float scale = MathHelper.clamp(w * 0.26F / total, 2.0F, 6.0F);

        int cx = w / 2;
        int maxW = (int) Math.min(w * 0.5F, 270.0F);
        OrderedTextBlock text = new OrderedTextBlock(tr, maxW);
        int logoH = (int) (9 * scale);
        int blockH = logoH + 16 + 16 + text.lines.size() * 11 + 18 + 4;
        int y = h / 2 - blockH / 2;

        MatrixStack m = c.getMatrices();
        drawLogo(c, tr, cx - total * scale / 2.0F, y, scale, fade);
        y += logoH + 16;

        // heading
        m.push();
        m.translate(cx, y, 0.0F);
        m.scale(1.5F, 1.5F, 1.0F);
        c.drawCenteredTextWithShadow(tr, Text.translatable("menu.hoodedstranger.disclaimer_title")
                .formatted(Formatting.BOLD), 0, 0, col(PINK, fade));
        m.pop();
        y += 22;

        // disclaimer
        for (OrderedText line : text.lines) {
            c.drawCenteredTextWithShadow(tr, line, cx, y, col(0x8A8A8A, fade));
            y += 11;
        }
        y += 18;

        // progress bar
        int bw = (int) Math.min(w * 0.5F, 280.0F);
        int x0 = cx - bw / 2;
        c.fill(x0, y, x0 + bw, y + 4, col(0x2B2B2B, fade));
        c.fill(x0, y, x0 + Math.round(bw * MathHelper.clamp(progress, 0.0F, 1.0F)), y + 4, col(PINK, fade));
    }

    private static final class OrderedTextBlock {
        final java.util.List<OrderedText> lines;

        OrderedTextBlock(TextRenderer tr, int maxW) {
            lines = tr.wrapLines(Text.translatable("menu.hoodedstranger.disclaimer"), maxW);
        }
    }
}
