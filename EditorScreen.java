package dev.pvpglass;

import java.nio.file.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class EditorScreen extends Screen {
    private static final int[] PALETTE = {
        0xFF000000, 0xFF555555, 0xFFAAAAAA, 0xFFFFFFFF, 0xFF7A1020, 0xFFFF3B4E,
        0xFFFF8A2A, 0xFFFFD83B, 0xFF1E7A34, 0xFF3BE072, 0xFF0F6E78, 0xFF35E6F2,
        0xFF182A8C, 0xFF3B7BFF, 0xFF5A1E8C, 0xFFA24BFF, 0xFFFF6FC8, 0xFF5A3A1E};
    private static final String[] BUTTONS = {"Карандаш", "Заливка", "Пипетка", "Светлее", "Темнее",
        "Отменить", "Очистить", "Оригинал", "Сохранить", "Назад"};

    private final Screen parent;
    private final String file;
    private final Deque<int[]> history = new ArrayDeque<>();
    private Textures.Image image;
    private int color = 0xFF35E6F2;
    private int tool;
    private String status = "Перетащи PNG в окно или рисуй. ПКМ: ластик";

    public EditorScreen(Screen parent, String file) {
        super(Component.literal(file));
        this.parent = parent;
        this.file = file;
        try {
            image = Textures.load(file);
        } catch (Exception e) {
            image = new Textures.Image(16, 16, new int[256]);
            status = "Не удалось прочитать текстуру";
        }
    }

    private int cell() { return Math.max(1, 160 / Math.max(image.w(), image.h())); }
    private int left() { return width / 2 - 180; }
    private int top() { return height / 2 - 105; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
        super.extractRenderState(g, mx, my, a);
        int x = left(), y = top(), c = cell();
        g.fill(x, y, x + 360, y + 210, 0xC0101828);
        g.text(font, file, x + 10, y + 8, 0xFFFFFFFF, false);
        for (int py = 0; py < image.h(); py++) {
            for (int px = 0; px < image.w(); px++) {
                int cx = x + 10 + px * c, cy = y + 22 + py * c;
                g.fill(cx, cy, cx + c, cy + c, (px + py) % 2 == 0 ? 0xFF3A4258 : 0xFF2C3346);
                g.fill(cx, cy, cx + c, cy + c, image.px()[py * image.w() + px]);
            }
        }
        for (int i = 0; i < PALETTE.length; i++) {
            int cx = x + 182 + (i % 6) * 17, cy = y + 22 + (i / 6) * 17;
            g.fill(cx, cy, cx + 15, cy + 15, PALETTE[i]);
        }
        g.text(font, "Цвет:", x + 182, y + 80, 0xFFFFFFFF, false);
        g.fill(x + 215, y + 76, x + 282, y + 90, color);
        for (int i = 0; i < BUTTONS.length; i++) {
            int bx = x + 182 + (i % 2) * 86, by = y + 96 + (i / 2) * 19;
            g.fill(bx, by, bx + 82, by + 16, i == tool ? 0x9035E6F2 : 0x40FFFFFF);
            g.text(font, BUTTONS[i], bx + 6, by + 4, 0xFFFFFFFF, false);
        }
        g.text(font, status, x + 10, y + 196, 0xFFB8C7E0, false);
    }

    private void remember() {
        history.push(image.px().clone());
        if (history.size() > 50) history.removeLast();
    }

    private void paint(double mx, double my, int button) {
        int c = cell();
        double fx = mx - left() - 10, fy = my - top() - 22;
        if (fx < 0 || fy < 0 || fx >= image.w() * c || fy >= image.h() * c) return;
        int x = (int) fx / c, y = (int) fy / c, at = y * image.w() + x;
        if (button == 1) image.px()[at] = 0;
        else if (tool == 0) image.px()[at] = color;
        else if (tool == 1) fill(x, y, image.px()[at]);
        else if (image.px()[at] != 0) color = image.px()[at];
    }

    private void fill(int x, int y, int from) {
        if (from == color) return;
        Deque<int[]> queue = new ArrayDeque<>();
        queue.add(new int[] {x, y});
        while (!queue.isEmpty()) {
            int[] p = queue.pop();
            if (p[0] < 0 || p[1] < 0 || p[0] >= image.w() || p[1] >= image.h()) continue;
            int at = p[1] * image.w() + p[0];
            if (image.px()[at] != from) continue;
            image.px()[at] = color;
            queue.add(new int[] {p[0] + 1, p[1]});
            queue.add(new int[] {p[0] - 1, p[1]});
            queue.add(new int[] {p[0], p[1] + 1});
            queue.add(new int[] {p[0], p[1] - 1});
        }
    }

    private int shade(int delta) {
        int r = Math.clamp(((color >> 16) & 255) + delta, 0, 255);
        int g = Math.clamp(((color >> 8) & 255) + delta, 0, 255);
        int b = Math.clamp((color & 255) + delta, 0, 255);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        for (int i = 0; i < PALETTE.length; i++) {
            int cx = left() + 182 + (i % 6) * 17, cy = top() + 22 + (i / 6) * 17;
            if (mx >= cx && mx < cx + 15 && my >= cy && my < cy + 15) {
                color = PALETTE[i];
                return true;
            }
        }
        for (int i = 0; i < BUTTONS.length; i++) {
            int bx = left() + 182 + (i % 2) * 86, by = top() + 96 + (i / 2) * 19;
            if (mx >= bx && mx < bx + 82 && my >= by && my < by + 16) {
                press(i);
                return true;
            }
        }
        remember();
        paint(mx, my, event.button());
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (tool == 0 || event.button() == 1) paint(event.x(), event.y(), event.button());
        return true;
    }

    private void press(int i) {
        try {
            switch (i) {
                case 0, 1, 2 -> tool = i;
                case 3 -> color = shade(24);
                case 4 -> color = shade(-24);
                case 5 -> {
                    if (!history.isEmpty()) image = new Textures.Image(image.w(), image.h(), history.pop());
                }
                case 6 -> {
                    remember();
                    Arrays.fill(image.px(), 0);
                }
                case 7 -> {
                    Files.deleteIfExists(Textures.custom(file));
                    Textures.apply();
                    image = Textures.load(file);
                    history.clear();
                    status = "Вернул оригинал";
                }
                case 8 -> {
                    Textures.save(file, image);
                    status = "Сохранено и применено";
                }
                default -> onClose();
            }
        } catch (Exception e) {
            status = "Ошибка, смотри лог";
            e.printStackTrace();
        }
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        try {
            var loaded = Textures.read(Files.newInputStream(paths.get(0)), false);
            history.clear();
            image = loaded;
            status = "Загружено. Нажми «Сохранить»";
        } catch (Exception e) {
            status = "Нужен PNG-файл";
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
