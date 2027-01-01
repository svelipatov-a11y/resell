package ru.perekup.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import ru.perekup.ModContent;
import ru.perekup.core.View;

/** Экран телефона: шапка, лента карточек с прокруткой, поле цены и вкладки внизу. */
public class PhoneScreen extends Screen {
    private static final String[] TABS = {"Лента", "Рынок", "Мои", "Чаты", "Профиль"};
    private static boolean dark = true;
    private static int tab = 0;
    private static final int W = 220;

    private record Hit(int x, int y, int w, int h, Runnable run) {
        boolean has(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private final List<Hit> hits = new ArrayList<>();
    private TextFieldWidget price;
    private int left, top, h, scroll, contentHeight, age;

    public PhoneScreen() { super(Text.literal("Перекуп")); }

    void select(int t) {
        tab = t;
        scroll = 0;
        if (t == 3) PerekupClient.send("read", 0, 0);
    }

    @Override
    protected void init() {
        h = Math.min(height - 12, 300);
        left = (width - W) / 2;
        top = (height - h) / 2;
        String old = price == null ? "" : price.getText();
        price = new TextFieldWidget(textRenderer, left + 48, top + h - 39, W - 56, 14, Text.literal("Цена"));
        price.setMaxLength(8);
        price.setTextPredicate(s -> s.matches("\\d*"));
        price.setText(old);
        addDrawableChild(price);
    }

    private int bg() { return dark ? 0xFF141416 : 0xFFF2F1F0; }
    private int cardColor() { return dark ? 0xFF232327 : 0xFFFFFFFF; }
    private int fg() { return dark ? 0xFFF2F2F2 : 0xFF141414; }
    private int muted() { return dark ? 0xFF9A9AA2 : 0xFF75757A; }

    private void text(DrawContext c, String s, int x, int y, int color) {
        c.drawText(textRenderer, s, x, y, color, false);
    }

    @Override
    public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
        super.renderBackground(c, mouseX, mouseY, delta);
        c.fill(left - 4, top - 4, left + W + 4, top + h + 4, 0xFF050505); // корпус телефона
        c.fill(left, top, left + W, top + h, bg());
    }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        super.render(c, mouseX, mouseY, delta);
        hits.clear();
        View v = PerekupClient.view;

        // шапка: собственный значок из двух ценников
        c.fill(left + 8, top + 7, left + 16, top + 15, 0xFF965EEB);
        c.fill(left + 13, top + 11, left + 21, top + 19, 0xFF00AAFF);
        text(c, "Перекуп", left + 26, top + 9, fg());
        String money = v == null ? "..." : v.balance + " ₽";
        text(c, money, left + W - 30 - textRenderer.getWidth(money), top + 9, 0xFF04C95B);
        button(c, left + W - 22, top + 6, 16, dark ? "☀" : "☾", false, mouseX, mouseY, () -> dark = !dark);

        int areaTop = top + 24, areaBottom = top + h - 44;
        text(c, "Цена, ₽:", left + 6, top + h - 36, muted());

        c.enableScissor(left, areaTop, left + W, areaBottom);
        int before = hits.size();
        int y = areaTop + 2 - scroll;
        if (v != null && v.tabs.size() == TABS.length) {
            for (View.Card card : v.tabs.get(tab)) y = drawCard(c, card, y, mouseX, mouseY);
            if (v.tabs.get(tab).isEmpty()) text(c, "Пока пусто", left + 80, areaTop + 30, muted());
        }
        c.disableScissor();
        contentHeight = y + scroll - areaTop;
        // кнопки за пределами видимой области не нажимаются
        for (int i = hits.size() - 1; i >= before; i--) {
            Hit hit = hits.get(i);
            if (hit.y < areaTop || hit.y + hit.h > areaBottom) hits.remove(i);
        }

        int tabWidth = W / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int index = i, x = left + i * tabWidth, ty = top + h - 20;
            String label = TABS[i] + (i == 3 && v != null && v.unread > 0 ? " •" + v.unread : "");
            text(c, label, x + (tabWidth - textRenderer.getWidth(label)) / 2, ty + 6, i == tab ? 0xFF00AAFF : muted());
            if (i == tab) c.fill(x + 6, ty, x + tabWidth - 6, ty + 2, 0xFF00AAFF);
            hits.add(new Hit(x, ty, tabWidth, 20, () -> select(index)));
        }
    }

    private void button(DrawContext c, int x, int y, int w, String label, boolean primary, int mx, int my, Runnable run) {
        Hit hit = new Hit(x, y, w, 14, run);
        int color = primary ? 0xFF00AAFF : (dark ? 0xFF3A3A40 : 0xFFE4E3E1);
        c.fill(x, y, x + w, y + 14, color);
        if (hit.has(mx, my)) c.fill(x, y, x + w, y + 14, 0x33FFFFFF);
        text(c, label, x + (w - textRenderer.getWidth(label)) / 2, y + 3, primary ? 0xFFFFFFFF : fg());
        hits.add(hit);
    }

    private int drawCard(DrawContext c, View.Card card, int y, int mx, int my) {
        int x = left + 5, w = W - 10;
        int textX = x + (card.icon > 0 ? 42 : 6), textWidth = x + w - textX - 4;

        List<OrderedText> title = textRenderer.wrapLines(Text.literal(card.title), textWidth);
        List<OrderedText> body = new ArrayList<>();
        for (String line : card.lines) body.addAll(textRenderer.wrapLines(Text.literal(line), textWidth));

        int textHeight = (title.size() + body.size() + 1) * 10 + (card.badge.isEmpty() ? 0 : 10);
        int contentH = Math.max(textHeight, card.icon > 0 ? 36 : 0) + 8;

        // раскладка кнопок по строкам
        List<int[]> places = new ArrayList<>();
        int bx = 0, row = 0;
        for (View.Button b : card.buttons) {
            int bw = textRenderer.getWidth(b.label) + 10;
            if (bx > 0 && bx + bw > w - 8) { bx = 0; row++; }
            places.add(new int[]{bx, row, bw});
            bx += bw + 3;
        }
        int total = contentH + (card.buttons.isEmpty() ? 0 : (row + 1) * 17);

        c.fill(x, y, x + w, y + total, cardColor());
        if (card.icon > 0) {
            ItemStack stack = new ItemStack(ModContent.GOODS);
            stack.set(DataComponentTypes.CUSTOM_MODEL_DATA, new CustomModelDataComponent(card.icon));
            c.getMatrices().push();
            c.getMatrices().translate(x + 4f, y + 4f, 0f);
            c.getMatrices().scale(2f, 2f, 1f);
            c.drawItem(stack, 0, 0);
            c.getMatrices().pop();
        }

        int ty = y + 5;
        if (!card.badge.isEmpty()) { text(c, card.badge, textX, ty, 0xFF965EEB); ty += 10; }
        for (OrderedText line : title) { c.drawText(textRenderer, line, textX, ty, fg(), false); ty += 10; }
        text(c, card.price, textX, ty, 0xFF04C95B);
        ty += 10;
        for (OrderedText line : body) { c.drawText(textRenderer, line, textX, ty, muted(), false); ty += 10; }

        for (int i = 0; i < card.buttons.size(); i++) {
            View.Button b = card.buttons.get(i);
            int[] p = places.get(i);
            button(c, x + 4 + p[0], y + contentH + p[1] * 17, p[2], b.label, i == 0, mx, my, () -> {
                long value = 0;
                if (b.input) {
                    if (price.getText().isEmpty()) { setFocused(price); return; }
                    value = Long.parseLong(price.getText());
                }
                PerekupClient.send(b.action, b.id, value);
            });
        }
        return y + total + 5;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            for (Hit hit : hits) {
                if (hit.has(mx, my)) {
                    client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1f));
                    hit.run.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        int max = Math.max(0, contentHeight - (h - 68));
        scroll = (int) Math.max(0, Math.min(max, scroll - vertical * 24));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!price.isFocused() && PerekupClient.key.matchesKey(keyCode, scanCode)) {
            close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void tick() {
        if (++age % 40 == 0) PerekupClient.send("sync", 0, 0);
    }

    @Override
    public boolean shouldPause() { return false; }
}
