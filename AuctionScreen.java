package dev.bebrik.donutauction;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.math.BigDecimal;
import java.util.*;

public class AuctionScreen extends Screen {
    private ItemStack selected = ItemStack.EMPTY;
    private String minText = "1k", minutesText = "5", error = "";

    public AuctionScreen() { super(Component.literal("Аукцион")); }

    @Override
    protected void init() {
        if (DonutAuction.auction == null) initSetup(); else initRunning();
    }

    private int slotX(int i) { return width / 2 - 99 + (i % 9) * 22; }
    private int slotY(int i) { return 40 + (i / 9) * 22; }

    private void initSetup() {
        for (int i = 0; i < 36; i++) {
            ItemStack stack = minecraft.player.getInventory().getItem(i);
            if (stack.isEmpty()) continue;
            addRenderableWidget(Button.builder(Component.empty(), b -> selected = stack.copy())
                .bounds(slotX(i), slotY(i), 20, 20).build());
        }
        EditBox min = new EditBox(font, width / 2 - 99, 150, 95, 18, Component.literal("Мин. цена"));
        min.setValue(minText);
        min.setResponder(s -> minText = s);
        addRenderableWidget(min);
        EditBox time = new EditBox(font, width / 2 + 4, 150, 95, 18, Component.literal("Минуты"));
        time.setValue(minutesText);
        time.setResponder(s -> minutesText = s);
        addRenderableWidget(time);
        addRenderableWidget(Button.builder(Component.literal("Начать аукцион"), b -> start())
            .bounds(width / 2 - 99, 176, 198, 20).build());
    }

    private void start() {
        BigDecimal min = Auction.amount(minText);
        int minutes = minutesText.matches("[0-9]{1,4}") ? Integer.parseInt(minutesText) : 0;
        if (selected.isEmpty()) { error = "Нажми на предмет"; return; }
        if (min == null) { error = "Неверная цена (пример: 500, 10k, 2.5m)"; return; }
        if (minutes < 1) { error = "Длительность: целое число минут"; return; }
        Auction a = new Auction();
        a.itemId = BuiltInRegistries.ITEM.getKey(selected.getItem()).toString();
        a.itemName = selected.getHoverName().getString();
        a.min = min;
        a.endsAt = System.currentTimeMillis() + minutes * 60_000L;
        DonutAuction.auction = a;
        DonutAuction.save();
        onClose();
    }

    private void initRunning() {
        addRenderableWidget(Button.builder(Component.literal("Копировать список возвратов"), b -> copyRefunds())
            .bounds(width / 2 - 100, height - 52, 200, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Убрать аукцион (Shift + клик)"), b -> {
            if (!minecraft.hasShiftDown()) return;
            DonutAuction.auction = null;
            DonutAuction.save();
            rebuildWidgets();
        }).bounds(width / 2 - 100, height - 28, 200, 20).build());
    }

    /** Команды /pay для всех, кроме лидера (плюс опоздавшие). */
    private void copyRefunds() {
        Auction a = DonutAuction.auction;
        Map<String, BigDecimal> back = new LinkedHashMap<>(a.totals);
        if (a.leader != null) back.remove(a.leader);
        a.late.forEach((n, v) -> back.merge(n, v, BigDecimal::add));
        StringBuilder out = new StringBuilder();
        back.forEach((n, v) -> out.append("/pay ").append(n).append(' ').append(v.toPlainString()).append('\n'));
        minecraft.keyboardHandler.setClipboard(out.toString());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(font, title, width / 2, 12, 0xFFFFFFFF);
        Auction a = DonutAuction.auction;
        if (a == null) {
            for (int i = 0; i < 36; i++) {
                ItemStack stack = minecraft.player.getInventory().getItem(i);
                if (!stack.isEmpty()) g.renderItem(stack, slotX(i) + 2, slotY(i) + 2);
            }
            String chosen = selected.isEmpty() ? "не выбран" : selected.getHoverName().getString();
            g.drawCenteredString(font, "Предмет: " + chosen, width / 2, 26, 0xFFFFD700);
            g.drawString(font, "Мин. цена", width / 2 - 99, 139, 0xFFAAAAAA, true);
            g.drawString(font, "Минуты", width / 2 + 4, 139, 0xFFAAAAAA, true);
            g.drawCenteredString(font, error, width / 2, 201, 0xFFFF5555);
            return;
        }
        g.drawCenteredString(font, a.itemName + "  •  " + DonutAuction.timeLeft(), width / 2, 26, 0xFFFFD700);
        var list = new ArrayList<>(a.totals.entrySet());
        list.sort((x, y) -> y.getValue().compareTo(x.getValue()));
        int y = 44;
        for (var e : list) {
            if (y > height - 70) break;
            boolean top = e.getKey().equals(a.leader);
            g.drawCenteredString(font, e.getKey() + ": " + Auction.money(e.getValue()) + (top ? "  ★" : ""),
                width / 2, y, top ? 0xFF55FF55 : 0xFFFFFFFF);
            y += 11;
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
