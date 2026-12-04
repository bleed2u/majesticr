package com.example.hoodedstranger.client;

import com.example.hoodedstranger.HoodedStrangerMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.LanguageOptionsScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.option.AttackIndicator;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.GraphicsMode;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.ParticlesMode;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.InputUtil;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Arm;
import net.minecraft.util.TranslatableOption;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * All the settings in one style: categories on the left, rows with a name and a value on the right, the row under the
 * mouse lit white. Sliders are dragged, toggles and lists are clicked, a key binding is clicked and then the new key
 * is pressed. Used by the pause menu and by the main menu.
 */
public final class SettingsPanel {
    private static final String[] CATEGORIES = {
            "set_controls", "set_keys", "set_sound", "set_graphics", "set_video", "set_other"};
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
    private KeyBinding listening;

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

    /** True while the panel waits for a key / mouse button for a key binding. */
    public boolean listening() {
        return listening != null;
    }

    // ------------------------------------------------------------ rows

    private abstract static class Row {
        final Text label;

        Row(Text label) {
            this.label = label;
        }

        boolean header() {
            return false;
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

    private static Row header(Text label) {
        return new Row(label) {
            @Override
            boolean header() {
                return true;
            }
        };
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

    private static <T extends TranslatableOption> Row cycle(Text label, SimpleOption<T> option, T[] values) {
        return new Row(label) {
            @Override
            String value() {
                return option.getValue().getText().getString();
            }

            @Override
            void click() {
                int index = Math.max(0, Arrays.asList(values).indexOf(option.getValue()));
                option.setValue(values[(index + 1) % values.length]);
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

    /** Slider for an integer option between min and max. */
    private static Row intSlider(Text label, SimpleOption<Integer> option, int min, int max) {
        return slider(label,
                () -> (option.getValue() - min) / (double) (max - min),
                p -> option.setValue(min + (int) Math.round(p * (max - min))),
                () -> String.valueOf(option.getValue()));
    }

    /** Slider for a 0..1 option shown as a percentage. */
    private static Row percentSlider(Text label, SimpleOption<Double> option) {
        return slider(label,
                () -> option.getValue(),
                p -> option.setValue(p),
                () -> Math.round(option.getValue() * 100.0) + "%");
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

    private Row keyRow(KeyBinding key) {
        return new Row(Text.translatable(key.getTranslationKey())) {
            @Override
            String value() {
                return listening == key ? "> ... <" : key.getBoundKeyLocalizedText().getString();
            }

            @Override
            void click() {
                listening = key;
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
                () -> Math.round(o.getMouseSensitivity().getValue() * 200.0) + "%"));
        controls.add(toggle(Text.translatable("options.invertMouse"), o.getInvertYMouse()));
        controls.add(toggle(Text.translatable("options.autoJump"), o.getAutoJump()));
        controls.add(toggle(t("opt_toggle_sneak"), o.getSneakToggled()));
        controls.add(toggle(t("opt_toggle_sprint"), o.getSprintToggled()));
        pages.add(controls);

        List<Row> keys = new ArrayList<>();
        KeyBinding[] sorted = o.allKeys.clone();
        Arrays.sort(sorted);
        String lastCategory = null;
        for (KeyBinding key : sorted) {
            if (!key.getCategory().equals(lastCategory)) {
                lastCategory = key.getCategory();
                keys.add(header(Text.translatable(lastCategory)));
            }
            keys.add(keyRow(key));
        }
        pages.add(keys);

        List<Row> sound = new ArrayList<>();
        for (SoundCategory cat : SoundCategory.values()) {
            sound.add(percentSlider(Text.translatable("soundCategory." + cat.getName()), o.getSoundVolumeOption(cat)));
        }
        sound.add(toggle(Text.translatable("options.showSubtitles"), o.getShowSubtitles()));
        pages.add(sound);

        List<Row> graphics = new ArrayList<>();
        graphics.add(intSlider(Text.translatable("options.fov"), o.getFov(), 30, 110));
        graphics.add(intSlider(Text.translatable("options.renderDistance"), o.getViewDistance(), 2, 32));
        graphics.add(slider(Text.translatable("options.framerateLimit"),
                () -> (o.getMaxFps().getValue() - 10) / 250.0,
                p -> o.getMaxFps().setValue((int) Math.round(p * 25) * 10 + 10),
                () -> o.getMaxFps().getValue() >= 260 ? "260+" : String.valueOf(o.getMaxFps().getValue())));
        graphics.add(percentSlider(Text.translatable("options.gamma"), o.getGamma()));
        graphics.add(toggle(Text.translatable("options.viewBobbing"), o.getBobView()));
        graphics.add(toggle(Text.translatable("options.vsync"), o.getEnableVsync()));
        graphics.add(toggle(Text.translatable("options.fullscreen"), o.getFullscreen()));
        pages.add(graphics);

        List<Row> video = new ArrayList<>();
        video.add(cycle(Text.translatable("options.graphics"), o.getGraphicsMode(), GraphicsMode.values()));
        video.add(cycle(Text.translatable("options.renderClouds"), o.getCloudRenderMode(), CloudRenderMode.values()));
        video.add(cycle(Text.translatable("options.particles"), o.getParticles(), ParticlesMode.values()));
        video.add(intSlider(Text.translatable("options.simulationDistance"), o.getSimulationDistance(), 5, 32));
        video.add(slider(Text.translatable("options.entityDistanceScaling"),
                () -> (o.getEntityDistanceScaling().getValue() - 0.5) / 4.5,
                p -> o.getEntityDistanceScaling().setValue(0.5 + Math.round(p * 18) / 4.0),
                () -> Math.round(o.getEntityDistanceScaling().getValue() * 100.0) + "%"));
        video.add(intSlider(Text.translatable("options.biomeBlendRadius"), o.getBiomeBlendRadius(), 0, 7));
        video.add(intSlider(Text.translatable("options.mipmapLevels"), o.getMipmapLevels(), 0, 4));
        video.add(percentSlider(Text.translatable("options.fovEffectScale"), o.getFovEffectScale()));
        video.add(toggle(Text.translatable("options.entityShadows"), o.getEntityShadows()));
        video.add(cycle(Text.translatable("options.attackIndicator"), o.getAttackIndicator(), AttackIndicator.values()));
        video.add(cycle(Text.translatable("options.mainHand"), o.getMainArm(), Arm.values()));
        pages.add(video);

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

    private int catH() {
        return Math.max(12, Math.min(ROW_H, h / CATEGORIES.length));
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
        int ch = catH();
        for (int i = 0; i < CATEGORIES.length; i++) {
            int ry = y + i * ch;
            boolean sel = i == category;
            boolean hover = mx >= x && mx < x + lw && my >= ry && my < ry + ch;
            c.fill(x, ry, x + lw, ry + ch, sel ? 0xFFEFEFEF : hover ? 0xE02A2D31 : 0xCC000000);
            c.drawText(tr, t(CATEGORIES[i]), x + 10, ry + (ch - 8) / 2, sel ? 0xFF111111 : 0xFFFFFFFF, false);
        }

        int rx0 = x + lw;
        int rx1 = x + w;
        c.fill(rx0, y, rx1, y + h, 0xCC000000);
        List<Row> rows = rows();
        scroll = MathHelper.clamp(scroll, 0, maxScroll());
        for (int r = 0; r < visibleRows() && scroll + r < rows.size(); r++) {
            Row row = rows.get(scroll + r);
            int ry = y + r * ROW_H;
            int ty = ry + (ROW_H - 8) / 2;
            if (row.header()) {
                c.drawText(tr, row.label, rx0 + 10, ty, 0xFF8BC34A, false);
                continue;
            }
            boolean hover = row == dragging || (mx >= rx0 && mx < rx1 && my >= ry && my < ry + ROW_H);
            if (hover) {
                c.fill(rx0, ry, rx1, ry + ROW_H, 0xFFEFEFEF);
            }
            int text = hover ? 0xFF111111 : 0xFFFFFFFF;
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

    private void bind(InputUtil.Key key) {
        mc.options.setKeyCode(listening, key);
        KeyBinding.updateKeysByCode();
        listening = null;
        mc.options.write();
    }

    public boolean keyPressed(int keyCode, int scanCode) {
        if (listening == null) {
            return false;
        }
        bind(keyCode == GLFW.GLFW_KEY_ESCAPE ? InputUtil.UNKNOWN_KEY : InputUtil.fromKeyCode(keyCode, scanCode));
        return true;
    }

    public boolean mouseClicked(double mx, double my, int button) {
        if (listening != null) {                                  // a mouse button as the new key
            bind(InputUtil.Type.MOUSE.createFromCode(button));
            return true;
        }
        if (button != 0 || !in(mx, my)) {
            return false;
        }
        int lw = leftW();
        if (mx < x + lw) {
            int index = (int) ((my - y) / catH());
            if (index >= 0 && index < CATEGORIES.length && index != category) {
                category = index;
                scroll = 0;
                play(HoodedStrangerMod.UI_TAB);
            }
            return true;
        }
        int visible = (int) ((my - y) / ROW_H);
        int index = visible + scroll;
        if (visible < visibleRows() && index >= 0 && index < rows().size()) {
            Row row = rows().get(index);
            if (row.header()) {
                return true;
            }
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
