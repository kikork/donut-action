package dev.bebrik.donutauction;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.nio.file.*;
import java.util.*;

public class DonutAuction implements ClientModInitializer {
    public static Auction auction;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("donutauction.json");
    // Одна и та же строка может прийти и в чат, и над хотбаром: считаем один раз.
    private record Seen(String line, boolean overlay, long time) {}
    private static final List<Seen> seen = new ArrayList<>();

    @Override
    public void onInitializeClient() {
        load();
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("donutauction", "main"));
        KeyMapping open = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "Открыть аукцион", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, category));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (open.consumeClick()) mc.setScreen(new AuctionScreen());
        });
        // Только системные сообщения сервера (не чат игроков).
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> onMessage(message.getString(), overlay));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("donutauction", "hud"), (g, delta) -> hud(g));
    }

    private static void onMessage(String line, boolean overlay) {
        Auction.Payment p = Auction.parse(line);
        if (p == null || auction == null) return;
        long now = System.currentTimeMillis();
        seen.removeIf(s -> now - s.time() > 3000);
        for (Iterator<Seen> it = seen.iterator(); it.hasNext(); ) {
            Seen s = it.next();
            if (s.overlay() != overlay && s.line().equals(line)) { it.remove(); return; }
        }
        seen.add(new Seen(line, overlay, now));
        auction.pay(p, now);
        save();
    }

    public static ItemStack icon() {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(auction.itemId)));
    }

    public static String timeLeft() {
        long s = (auction.endsAt - System.currentTimeMillis() + 999) / 1000;
        if (s <= 0) return "окончен";
        return String.format("%d:%02d", s / 60, s % 60);
    }

    private static void hud(GuiGraphics g) {
        if (auction == null) return;
        var font = Minecraft.getInstance().font;
        boolean running = auction.running(System.currentTimeMillis());
        g.fill(4, 4, 184, 52, 0xB0000000);
        g.renderItem(icon(), 8, 8);
        g.drawString(font, auction.itemName, 28, 8, 0xFFFFFFFF, true);
        g.drawString(font, timeLeft() + "  мин. " + Auction.money(auction.min), 28, 19, 0xFFAAAAAA, true);
        String top = auction.leader == null
            ? (running ? "Ставок пока нет" : "Никто не заплатил")
            : (running ? "Лидер: " : "Победил: ") + auction.leader;
        g.drawString(font, top, 8, 30, 0xFFFFD700, true);
        if (auction.leader != null)
            g.drawString(font, Auction.money(auction.totals.get(auction.leader)), 8, 41, 0xFF55FF55, true);
    }

    public static void save() {
        try {
            if (auction == null) Files.deleteIfExists(FILE);
            else Files.writeString(FILE, new Gson().toJson(auction));
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void load() {
        try {
            if (Files.exists(FILE)) auction = new Gson().fromJson(Files.readString(FILE), Auction.class);
        } catch (Exception e) { e.printStackTrace(); }
    }
}
