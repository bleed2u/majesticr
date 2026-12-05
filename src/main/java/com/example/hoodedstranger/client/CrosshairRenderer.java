package com.example.hoodedstranger.client;

import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

/** Draws the crosshair of {@link CrosshairConfig} with plain rectangles, centred on (cx, cy). */
public final class CrosshairRenderer {
    private CrosshairRenderer() {
    }

    public static void draw(DrawContext c, int cx, int cy) {
        int size = CrosshairConfig.size;
        int t = CrosshairConfig.thickness;
        int gap = CrosshairConfig.gap;
        List<int[]> rects = new ArrayList<>();
        switch (CrosshairConfig.style) {
            case DOT -> dot(rects, cx, cy, Math.max(2, size / 3 + t - 1));
            case CROSS -> {
                rects.add(new int[]{cx - size, cy - t / 2, cx + size + 1, cy - t / 2 + t});
                rects.add(new int[]{cx - t / 2, cy - size, cx - t / 2 + t, cy - t / 2});
                rects.add(new int[]{cx - t / 2, cy - t / 2 + t, cx - t / 2 + t, cy + size + 1});
            }
            case GAP_CROSS -> arms(rects, cx, cy, size, t, gap, true);
            case T_SHAPE -> arms(rects, cx, cy, size, t, gap, false);
            case CIRCLE -> ring(rects, cx, cy, size, t);
            case CIRCLE_DOT -> {
                ring(rects, cx, cy, size, t);
                dot(rects, cx, cy, Math.max(2, t + 1));
            }
        }
        int alpha = Math.round(255 * CrosshairConfig.opacity / 100.0F);
        int color = alpha << 24 | CrosshairConfig.red << 16 | CrosshairConfig.green << 8 | CrosshairConfig.blue;
        if (CrosshairConfig.outline) {
            int shadow = Math.round(alpha * 0.65F) << 24;               // outlines first, so they never cover the fill
            for (int[] r : rects) {
                c.fill(r[0] - 1, r[1] - 1, r[2] + 1, r[3] + 1, shadow);
            }
        }
        for (int[] r : rects) {
            c.fill(r[0], r[1], r[2], r[3], color);
        }
    }

    private static void dot(List<int[]> rects, int cx, int cy, int side) {
        int x = cx - side / 2;
        int y = cy - side / 2;
        rects.add(new int[]{x, y, x + side, y + side});
    }

    /** Four arms (three for the T shape: no upper one) of the given length, starting {@code gap} from the centre. */
    private static void arms(List<int[]> rects, int cx, int cy, int size, int t, int gap, boolean top) {
        int a = t / 2;
        rects.add(new int[]{cx - gap - size, cy - a, cx - gap, cy - a + t});              // left
        rects.add(new int[]{cx + gap + 1, cy - a, cx + gap + 1 + size, cy - a + t});      // right
        rects.add(new int[]{cx - a, cy + gap + 1, cx - a + t, cy + gap + 1 + size});      // bottom
        if (top) {
            rects.add(new int[]{cx - a, cy - gap - size, cx - a + t, cy - gap});          // top
        }
    }

    /** A ring of the given radius, built from horizontal runs. */
    private static void ring(List<int[]> rects, int cx, int cy, int radius, int t) {
        double outer = radius + t / 2.0 + 0.5;
        double inner = Math.max(0.0, radius - t / 2.0 + 0.5);
        for (int dy = (int) -Math.floor(outer); dy <= (int) Math.floor(outer); dy++) {
            int xo = (int) Math.round(Math.sqrt(Math.max(0.0, outer * outer - dy * dy)));
            if (Math.abs(dy) < inner) {
                int xi = (int) Math.round(Math.sqrt(inner * inner - dy * dy));
                rects.add(new int[]{cx - xo, cy + dy, cx - xi + 1, cy + dy + 1});
                rects.add(new int[]{cx + xi, cy + dy, cx + xo + 1, cy + dy + 1});
            } else {
                rects.add(new int[]{cx - xo, cy + dy, cx + xo + 1, cy + dy + 1});
            }
        }
    }
}
