package dev.pvpglass;

import java.util.*;
import java.util.function.*;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ParticleStatus;

public class GlassScreen extends Screen {
    private static final Style FONT = Style.EMPTY.withFont(
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("pvpglass", "ui")));

    private record Tile(String name, Supplier<String> value, IntSupplier dot, IntConsumer click) {}

    private final long opened = System.currentTimeMillis();
    private final Map<String, Float> anim = new HashMap<>();
    private int tab;
    private Textures.Group group;
    private long last = System.nanoTime();
    private float delta;
    private String status = "Выбери предмет";

    public GlassScreen() {
        super(Component.literal("PvP Glass"));
    }

    private int w() { return Math.min(360, width - 10); }
    private int h() { return 226; }
    private int left() { return (width - w()) / 2; }
    private int top() { return (height - h()) / 2; }

    private List<Tile> tiles() {
        List<Tile> list = new ArrayList<>();
        if (tab == 0) {
            if (group == null) {
                for (var g : Textures.GROUPS) {
                    list.add(new Tile(g.name(), () -> ">", () -> 0x35E6F2, d -> group = g));
                }
            } else {
                list.add(new Tile("Назад", () -> "<", () -> 0x666A75, d -> group = null));
                for (String file : group.files()) {
                    if (!Textures.exists(file)) continue;
                    boolean own = java.nio.file.Files.exists(Textures.custom(file));
                    list.add(new Tile(file.substring(file.lastIndexOf('/') + 1).replace('_', ' '),
                            () -> "", () -> own ? 0x3BE072 : 0x666A75,
                            d -> minecraft.gui.setScreen(new EditorScreen(this, file))));
                }
            }
            return list;
        }
        var o = minecraft.options;
        list.add(new Tile("Буст FPS", () -> "Нажми", () -> 0x3BE072, d -> preset(6, ParticleStatus.MINIMAL, CloudStatus.OFF, false, 0.5)));
        list.add(new Tile("Баланс", () -> "Нажми", () -> 0x35E6F2, d -> preset(12, ParticleStatus.DECREASED, CloudStatus.FAST, true, 1.0)));
        list.add(new Tile("Прорисовка", () -> o.renderDistance().get() + " чанков", () -> 0x3B7BFF,
                d -> o.renderDistance().set(Math.max(2, Math.min(32, o.renderDistance().get() + d)))));
        list.add(new Tile("Частицы", () -> switch (o.particles().get()) {
            case ALL -> "Все";
            case DECREASED -> "Меньше";
            case MINIMAL -> "Минимум";
        }, () -> 0xA24BFF, d -> o.particles().set(ParticleStatus.values()[Math.floorMod(o.particles().get().ordinal() + d, 3)])));
        list.add(toggle("Тени существ", () -> o.entityShadows().get(), () -> o.entityShadows().set(!o.entityShadows().get())));
        list.add(toggle("Верт. синхр.", () -> o.enableVsync().get(), () -> o.enableVsync().set(!o.enableVsync().get())));
        list.add(toggle("Облака", () -> o.cloudStatus().get() != CloudStatus.OFF,
                () -> o.cloudStatus().set(o.cloudStatus().get() == CloudStatus.OFF ? CloudStatus.FAST : CloudStatus.OFF)));
        list.add(new Tile("Лимит FPS", () -> o.framerateLimit().get() >= 260 ? "Нет" : String.valueOf(o.framerateLimit().get()), () -> 0xFFC43B,
                d -> o.framerateLimit().set(Math.max(30, Math.min(260, o.framerateLimit().get() + d * 10)))));
        return list;
    }

    private Tile toggle(String name, BooleanSupplier on, Runnable flip) {
        return new Tile(name, () -> on.getAsBoolean() ? "Вкл" : "Выкл",
                () -> on.getAsBoolean() ? 0x3BE072 : 0x666A75, d -> flip.run());
    }

    private void preset(int distance, ParticleStatus particles, CloudStatus clouds, boolean shadows, double entities) {
        var o = minecraft.options;
        o.renderDistance().set(distance);
        o.particles().set(particles);
        o.cloudStatus().set(clouds);
        o.entityShadows().set(shadows);
        o.entityDistanceScaling().set(entities);
        o.biomeBlendRadius().set(shadows ? 2 : 0);
        status = "Пресет применён";
    }

    private float ease(String key, float target) {
        float v = anim.getOrDefault(key, key.equals("tab") ? target : 0f);
        v += (target - v) * Math.min(1f, delta * 14f);
        anim.put(key, v);
        return v;
    }

    private static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        for (int i = 0; i < r; i++) {
            int in = r - (int) Math.round(Math.sqrt(r * r - (r - i - 0.5) * (r - i - 0.5)));
            g.fill(x + in, y + i, x + w - in, y + i + 1, color);
            g.fill(x + in, y + h - i - 1, x + w - in, y + h - i, color);
        }
        g.fill(x, y + r, x + w, y + h - r, color);
    }

    private static void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int alpha) {
        round(g, x - 1, y - 1, w + 2, h + 2, r + 1, (alpha + 20) << 24 | 0xFFFFFF);
        round(g, x, y, w, h, r, 0x70101828);
        round(g, x, y, w, h, r, alpha << 24 | 0xDDEBFF);
        g.fill(x + r, y + 1, x + w - r, y + 2, 0x60FFFFFF);
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, Component.literal(s).withStyle(FONT), x, y, color, false);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private int[] cell(int i) {
        int cw = (w() - 30) / 2;
        return new int[] {left() + 10 + (i % 2) * (cw + 10), top() + 48 + (i / 2) * 25, cw, 21};
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
        super.extractRenderState(g, mx, my, a);
        long now = System.nanoTime();
        delta = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        float t = Math.min(1f, (System.currentTimeMillis() - opened) / 280f);
        int slide = (int) (30 * Math.pow(1 - t, 3));
        int x = left(), y = top() + slide;

        glass(g, x, y, w(), h(), 12, 26);
        int tw = (w() - 20) / 2;
        int indicator = x + 10 + Math.round(ease("tab", tab) * tw);
        glass(g, indicator, y + 22, tw, 18, 8, 55);
        text(g, "PvP Glass", x + 12, y + 8, 0xFFFFFFFF);
        text(g, "Текстуры", x + 10 + tw / 2 - 20, y + 27, 0xFFFFFFFF);
        text(g, "Оптимизация", x + 10 + tw + tw / 2 - 28, y + 27, 0xFFFFFFFF);

        var list = tiles();
        for (int i = 0; i < list.size(); i++) {
            int[] c = cell(i);
            Tile tile = list.get(i);
            float hover = ease(tab + ":" + i, in(mx, my, c[0], c[1], c[2], c[3]) ? 1 : 0);
            int cy = c[1] + slide - Math.round(hover * 2);
            glass(g, c[0], cy, c[2], c[3], 7, 18 + Math.round(hover * 34));
            round(g, c[0] + 7, cy + 7, 7, 7, 3, 0xFF000000 | tile.dot().getAsInt());
            text(g, tile.name(), c[0] + 20, cy + 6, 0xFFFFFFFF);
            String value = tile.value().get();
            int vw = font.width(Component.literal(value).withStyle(FONT));
            text(g, value, c[0] + c[2] - vw - 8, cy + 6, 0xFFB8C7E0);
        }

        text(g, status, x + 12, y + h() - 19, 0xFFB8C7E0);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int tw = (w() - 20) / 2;
        if (in(mx, my, left() + 10, top() + 22, tw * 2, 18)) {
            tab = mx < left() + 10 + tw ? 0 : 1;
            return true;
        }
        var list = tiles();
        for (int i = 0; i < list.size(); i++) {
            int[] c = cell(i);
            if (in(mx, my, c[0], c[1], c[2], c[3])) {
                list.get(i).click().accept(event.button() == 1 ? -1 : 1);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void onClose() {
        minecraft.options.save();
        minecraft.gui.setScreen(null);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
