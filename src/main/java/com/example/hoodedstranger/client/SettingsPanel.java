package com.example.hoodedstranger.client;

import com.example.hoodedstranger.HoodedStrangerMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.ControlsOptionsScreen;
import net.minecraft.client.gui.screen.option.LanguageOptionsScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.option.VideoOptionsScreen;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * Settings in the style of the reference: a list of categories on the left, rows with a name and a value on the
 * right, the row under the mouse lit white. Used by the pause menu and by the main menu.
 */
public final class SettingsPanel {
    private static final String[] CATEGORIES = {"set_controls", "set_sound", "set_graphics", "set_other"};
    private static final int ROW_H = 22;

    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final Screen parent;
    private final Consumer<Screen> opener;
    private final List<List<Row>> pages = new ArrayList<>();

    private int x;
    private int y;
    private int w;
    private int h;
    private int category;
    private int scroll;
    private Row dragging;

    public SettingsPanel(Screen parent, Consumer<Screen> opener) {
        this.parent = parent;
        this.opener = opener;
        build();
    }

    public void setBounds(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
    }

    // ------------------------------------------------------------ rows

    private abstract static class Row {
        final Text label;

        Row(Text label) {
            this.label = label;
        }

        boolean slider() {
            return false;
        }

        double progress() {
            return 0;
        }

        void setProgress(double p) {
        }

        String value() {
            return "";
        }

        void click() {
        }
    }

    private static Row toggle(Text label, SimpleOption<Boolean> option) {
        return new Row(label) {
            @Override
            String value() {
                return Text.translatable(option.getValue() ? "options.on" : "options.off").getString();
            }

            @Override
            void click() {
                option.setValue(!option.getValue());
            }
        };
    }

    private static Row slider(Text label, DoubleSupplier get, DoubleConsumer set, Supplier<String> value) {
        return new Row(label) {
            @Override
            boolean slider() {
                return true;
            }

            @Override
            double progress() {
                return MathHelper.clamp(get.getAsDouble(), 0.0, 1.0);
            }

            @Override
            void setProgress(double p) {
                set.accept(MathHelper.clamp(p, 0.0, 1.0));
            }

            @Override
            String value() {
                return value.get();
            }
        };
    }

    private static Row action(Text label, Runnable run) {
        return new Row(label) {
            @Override
            String value() {
                return ">";
            }

            @Override
            void click() {
                run.run();
            }
        };
    }

    private static Text t(String key) {
        return Text.translatable("menu.hoodedstranger." + key);
    }

    private void open(Screen screen) {
        opener.accept(screen);
    }

    private void build() {
        GameOptions o = mc.options;

        List<Row> controls = new ArrayList<>();
        controls.add(slider(Text.translatable("options.sensitivity"),
                () -> o.getMouseSensitivity().getValue(),
                p -> o.getMouseSensitivity().setValue(p),
                () -> (int) Math.round(o.getMouseSensitivity().getValue() * 200.0) + "%"));
        controls.add(toggle(Text.translatable("options.invertMouse"), o.getInvertYMouse()));
        controls.add(toggle(Text.translatable("options.autoJump"), o.getAutoJump()));
        controls.add(toggle(t("opt_toggle_sneak"), o.getSneakToggled()));
        controls.add(toggle(t("opt_toggle_sprint"), o.getSprintToggled()));
        controls.add(action(Text.translatable("options.controls"), () -> open(new ControlsOptionsScreen(parent, o))));
        pages.add(controls);

        List<Row> sound = new ArrayList<>();
        for (SoundCategory cat : SoundCategory.values()) {
            SimpleOption<Double> option = o.getSoundVolumeOption(cat);
            sound.add(slider(Text.translatable("soundCategory." + cat.getName()),
                    () -> option.getValue(),
                    p -> option.setValue(p),
                    () -> (int) Math.round(option.getValue() * 100.0) + "%"));
        }
        sound.add(toggle(Text.translatable("options.showSubtitles"), o.getShowSubtitles()));
        pages.add(sound);

        List<Row> graphics = new ArrayList<>();
        graphics.add(slider(Text.translatable("options.fov"),
                () -> (o.getFov().getValue() - 30) / 80.0,
                p -> o.getFov().setValue((int) Math.round(30 + p * 80)),
                () -> String.valueOf(o.getFov().getValue())));
        graphics.add(slider(Text.translatable("options.renderDistance"),
                () -> (o.getViewDistance().getValue() - 2) / 30.0,
                p -> o.getViewDistance().setValue((int) Math.round(2 + p * 30)),
                () -> String.valueOf(o.getViewDistance().getValue())));
        graphics.add(slider(Text.translatable("options.framerateLimit"),
                () -> (o.getMaxFps().getValue() - 10) / 250.0,
                p -> o.getMaxFps().setValue((int) Math.round(p * 25) * 10 + 10),
                () -> o.getMaxFps().getValue() >= 260 ? "260+" : String.valueOf(o.getMaxFps().getValue())));
        graphics.add(slider(Text.translatable("options.gamma"),
                () -> o.getGamma().getValue(),
                p -> o.getGamma().setValue(p),
                () -> (int) Math.round(o.getGamma().getValue() * 100.0) + "%"));
        graphics.add(toggle(Text.translatable("options.viewBobbing"), o.getBobView()));
        graphics.add(toggle(Text.translatable("options.vsync"), o.getEnableVsync()));
        graphics.add(action(Text.translatable("options.video"), () -> open(new VideoOptionsScreen(parent, o))));
        pages.add(graphics);

        List<Row> other = new ArrayList<>();
        other.add(action(Text.translatable("options.language"),
                () -> open(new LanguageOptionsScreen(parent, o, mc.getLanguageManager()))));
        other.add(action(t("all_settings"), () -> open(new OptionsScreen(parent, o))));
        pages.add(other);
    }

    // ------------------------------------------------------------ layout helpers

    private int leftW() {
        return Math.max(80, w * 27 / 100);
    }

    private int barW() {
        return Math.min(110, (w - leftW()) / 3);
    }

    private int barX() {
        return x + w - 10 - barW();
    }

    private int visibleRows() {
        return Math.max(1, h / ROW_H);
    }

    private List<Row> rows() {
        return pages.get(category);
    }

    private int maxScroll() {
        return Math.max(0, rows().size() - visibleRows());
    }

    private boolean in(double mx, double my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void play(SoundEvent sound) {
        mc.getSoundManager().play(PositionedSoundInstance.master(sound, 1.0F));
    }

    // ------------------------------------------------------------ drawing

    public void render(DrawContext c, TextRenderer tr, int mx, int my) {
        int lw = leftW();
        for (int i = 0; i < CATEGORIES.length; i++) {
            int ry = y + i * ROW_H;
            if (ry + ROW_H > y + h) {
                break;
            }
            boolean sel = i == category;
            boolean hover = mx >= x && mx < x + lw && my >= ry && my < ry + ROW_H;
            c.fill(x, ry, x + lw, ry + ROW_H, sel ? 0xFFEFEFEF : hover ? 0xE02A2D31 : 0xCC000000);
            c.drawText(tr, t(CATEGORIES[i]), x + 10, ry + (ROW_H - 8) / 2, sel ? 0xFF111111 : 0xFFFFFFFF, false);
        }

        int rx0 = x + lw;
        int rx1 = x + w;
        c.fill(rx0, y, rx1, y + h, 0xCC000000);
        List<Row> rows = rows();
        scroll = MathHelper.clamp(scroll, 0, maxScroll());
        for (int r = 0; r < visibleRows() && scroll + r < rows.size(); r++) {
            Row row = rows.get(scroll + r);
            int ry = y + r * ROW_H;
            boolean hover = row == dragging || (mx >= rx0 && mx < rx1 && my >= ry && my < ry + ROW_H);
            if (hover) {
                c.fill(rx0, ry, rx1, ry + ROW_H, 0xFFEFEFEF);
            }
            int text = hover ? 0xFF111111 : 0xFFFFFFFF;
            int ty = ry + (ROW_H - 8) / 2;
            c.drawText(tr, row.label, rx0 + 10, ty, text, false);
            String value = row.value();
            if (row.slider()) {
                int bw = barW();
                int bx = barX();
                int by = ry + (ROW_H - 6) / 2;
                c.fill(bx, by, bx + bw, by + 6, 0xFF4E6B4E);
                c.fill(bx, by, bx + (int) Math.round(bw * row.progress()), by + 6, 0xFFB7E4B7);
                c.drawText(tr, value, bx - 8 - tr.getWidth(value), ty, text, false);
            } else {
                c.drawText(tr, value, rx1 - 10 - tr.getWidth(value), ty, text, false);
            }
        }
        int max = maxScroll();
        if (max > 0) {                                           // scroll bar
            int trackH = visibleRows() * ROW_H;
            int barH = Math.max(12, trackH * visibleRows() / rows.size());
            int barY = y + (trackH - barH) * scroll / max;
            c.fill(rx1 - 4, y, rx1 - 1, y + trackH, 0x55000000);
            c.fill(rx1 - 4, barY, rx1 - 1, barY + barH, 0xFFEFEFEF);
        }
    }

    // ------------------------------------------------------------ input

    private void drag(double mx) {
        if (dragging != null) {
            dragging.setProgress((mx - barX()) / barW());
        }
    }

    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0 || !in(mx, my)) {
            return false;
        }
        int lw = leftW();
        int index = (int) ((my - y) / ROW_H);
        if (mx < x + lw) {
            if (index >= 0 && index < CATEGORIES.length && index != category) {
                category = index;
                scroll = 0;
                play(HoodedStrangerMod.UI_TAB);
            }
            return true;
        }
        index += scroll;
        if (index >= 0 && index < rows().size() && (my - y) / ROW_H < visibleRows()) {
            Row row = rows().get(index);
            if (row.slider()) {
                if (mx >= barX() - 6) {
                    dragging = row;
                    drag(mx);
                }
            } else {
                play(HoodedStrangerMod.UI_CONFIRM);
                row.click();
            }
        }
        return true;
    }

    public boolean mouseDragged(double mx) {
        if (dragging == null) {
            return false;
        }
        drag(mx);
        return true;
    }

    public boolean mouseReleased() {
        if (dragging == null) {
            return false;
        }
        dragging = null;
        mc.options.write();
        return true;
    }

    public boolean mouseScrolled(double mx, double my, double amount) {
        if (!in(mx, my) || mx < x + leftW()) {
            return false;
        }
        scroll = MathHelper.clamp(scroll - (int) Math.signum(amount), 0, maxScroll());
        return true;
    }
}
