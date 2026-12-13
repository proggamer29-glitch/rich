package com.moneyfx;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.ArrayDeque;

public class MoneyFxClient implements ClientModInitializer {
    private record Show(Tier tier, String name, double amount) {}

    private final ArrayDeque<Show> queue = new ArrayDeque<>();
    private final Popups popups = new Popups();
    private Show current;
    private long start;
    private int soundStep;

    @Override
    public void onInitializeClient() {
        // Server messages only, never signed player chat.
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            Payments.Payment p = Payments.parse(message.getString());
            if (p != null) add(p.name(), p.amount());
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("moneyfx", "show"),
                (graphics, delta) -> render(graphics));

        // /moneyfx 1b  -> preview without anyone paying you
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
                ClientCommandManager.literal("moneyfx")
                        .then(ClientCommandManager.argument("amount", StringArgumentType.word())
                                .executes(ctx -> {
                                    Double v = Payments.amount(StringArgumentType.getString(ctx, "amount"));
                                    if (v == null || Tier.of(v) == null) {
                                        ctx.getSource().sendError(Component.literal("Use 1m, 10m, 100m or 1b"));
                                        return 0;
                                    }
                                    add(Minecraft.getInstance().getUser().getName(), v); // your own head
                                    return 1;
                                }))));
    }

    private void add(String name, double amount) {
        Tier tier = Tier.of(amount);
        if (tier == null) return;
        popups.add(name, amount, System.nanoTime());
        if (queue.size() < 10) queue.add(new Show(tier, name, amount));
    }

    private void render(GuiGraphics g) {
        renderShow(g);
        popups.draw(new McCanvas(g), System.nanoTime()); // drawn last so it stays on top
    }

    private void renderShow(GuiGraphics g) {
        if (current == null) {
            current = queue.poll();
            if (current == null) return;
            start = System.nanoTime();
            soundStep = 0;
        }
        float t = (System.nanoTime() - start) / 1e9f;
        if (t >= current.tier().seconds) {
            current = null;
            return;
        }
        sounds(current.tier(), t);
        Animations.draw(new McCanvas(g), current.tier(), current.name(), current.amount(), t);
    }

    private void sounds(Tier tier, float t) {
        switch (tier) {
            case FIREWORKS -> {
                if (soundStep < 9 && t >= 0.6f + soundStep * 0.5f) {
                    play(SoundEvents.FIREWORK_ROCKET_BLAST, 1f);
                    soundStep++;
                }
            }
            case ROCKET -> {
                if (soundStep == 0) { play(SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.6f); soundStep++; }
                else if (soundStep == 1 && t >= 0.8f) { play(SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8f); soundStep++; }
            }
            case BLACK_HOLE -> {
                if (soundStep == 0) { play(SoundEvents.PORTAL_TRIGGER, 0.8f); soundStep++; }
                else if (soundStep == 1 && t >= 6.2f) { play(SoundEvents.GENERIC_EXPLODE.value(), 1.4f); soundStep++; }
            }
            case NUKE -> {
                if (soundStep < 4 && t >= soundStep * 0.5f) { play(SoundEvents.ANVIL_LAND, 1.8f); soundStep++; }
                else if (soundStep == 4 && t >= 2f) { play(SoundEvents.GENERIC_EXPLODE.value(), 0.5f); soundStep++; }
                else if (soundStep == 5 && t >= 2.4f) { play(SoundEvents.GENERIC_EXPLODE.value(), 0.7f); soundStep++; }
            }
        }
    }

    // Tab list first. Otherwise Minecraft looks the name up in the background and
    // shows a default skin until it arrives (or for good, e.g. Bedrock names).
    private static PlayerSkin skin(String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(name);
            if (info != null) return info.getSkin();
        }
        return mc.playerSkinRenderCache()
                .getOrDefault(ResolvableProfile.createUnresolved(name))
                .playerSkin();
    }

    private void play(SoundEvent sound, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, 0.8f));
    }

    private record McCanvas(GuiGraphics g) implements Canvas {
        public void head(String name, int x, int y, int size) {
            PlayerFaceRenderer.draw(g, skin(name), x, y, size);
        }
        public int width() { return g.guiWidth(); }
        public int height() { return g.guiHeight(); }
        public void rect(int x1, int y1, int x2, int y2, int argb) { g.fill(x1, y1, x2, y2, argb); }
        public void text(String s, int centerX, int y, float scale, int argb) {
            g.pose().pushMatrix();
            g.pose().translate(centerX, y);
            g.pose().scale(scale, scale);
            g.drawCenteredString(Minecraft.getInstance().font, s, 0, 0, argb);
            g.pose().popMatrix();
        }
    }
}
