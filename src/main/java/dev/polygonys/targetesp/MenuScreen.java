package dev.polygonys.targetesp;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.function.Supplier;

/** Чёрное меню настроек. ЛКМ по кнопке переключает значение по кругу. */
public class MenuScreen extends Screen {
    private static final int W = 360;
    private static final int H = 192;
    private int row;

    private final Screen parent;

    public MenuScreen(Screen parent) {
        super(Text.literal("Target ESP"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Config c = TargetEspClient.config;
        row = 0;
        option(() -> "Target ESP: " + onOff(c.enabled), () -> c.enabled = !c.enabled);
        option(() -> "Таргет есп: " + Config.STYLE_NAMES[c.style], () -> {
            c.style = (c.style + 1) % Config.STYLE_NAMES.length;
            clearAndInit(); // показать настройки выбранного
        });
        if (c.style == Config.SOULS) {
            option(() -> "Цвет душ: " + Config.COLOR_NAMES[c.color], () -> c.color = (c.color + 1) % Config.COLORS.length);
            option(() -> "Количество душ: " + c.count, () -> c.count = next(c.count, 2, 5, 1));
            option(() -> "Размер душ: " + c.size + "%", () -> c.size = next(c.size, 50, 200, 25));
            option(() -> "Скорость: " + c.speed + "%", () -> c.speed = next(c.speed, 50, 200, 25));
            option(() -> "Длина хвоста: " + c.tail + "%", () -> c.tail = next(c.tail, 50, 175, 25));
        } else if (c.style == Config.HEART) {
            option(() -> "Цвет сердца: " + Config.HEART_COLOR_NAMES[c.heartColor],
                    () -> c.heartColor = (c.heartColor + 1) % Config.HEART_COLORS.length);
            option(() -> "Размер сердца: " + c.heartSize + "%", () -> c.heartSize = next(c.heartSize, 50, 175, 25));
        } else if (c.style == Config.RING) {
            option(() -> "Цвет кольца: " + Config.COLOR_NAMES[c.ringColor],
                    () -> c.ringColor = (c.ringColor + 1) % Config.COLORS.length);
            option(() -> "Скорость кольца: " + c.ringSpeed + "%", () -> c.ringSpeed = next(c.ringSpeed, 50, 200, 25));
        } else {
            option(() -> "Размер кота: " + c.catSize + "%", () -> c.catSize = next(c.catSize, 50, 200, 25));
        }
        option(() -> "Игроки: " + onOff(c.players), () -> c.players = !c.players);
        option(() -> "Мобы: " + onOff(c.mobs), () -> c.mobs = !c.mobs);
        option(() -> "Показывать ближе: " + c.range + " бл.", () -> c.range = next(c.range, 3, 15, 3));
        option(() -> "Держать на цели: " + c.hold + " сек", () -> c.hold = next(c.hold, 0, 5, 1));
    }

    private static int next(int value, int min, int max, int step) {
        return value + step > max || value + step < min ? min : value + step;
    }

    private static String onOff(boolean value) {
        return value ? "ВКЛ" : "ВЫКЛ";
    }

    private void option(Supplier<String> label, Runnable action) {
        int column = row % 2;
        int y = (height - H) / 2 + 24 + row++ / 2 * 20;
        addDrawableChild(ButtonWidget.builder(Text.literal(label.get()), button -> {
            action.run();
            button.setMessage(Text.literal(label.get()));
        }).dimensions((width - W) / 2 + 8 + column * 174, y, 170, 18).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        int x = (width - W) / 2;
        int y = (height - H) / 2;
        context.fill(x, y, x + W, y + H, 0xF0000000);
        context.fill(x, y, x + W, y + 1, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, y + 9, 0xFFFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void close() {
        TargetEspClient.config.save();
        client.setScreen(parent); // назад в Mod Menu или в игру
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
