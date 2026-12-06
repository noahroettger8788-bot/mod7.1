package com.animepowers.client;

import com.animepowers.power.Power;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

import java.util.Locale;

/**
 * Kleine Anzeige unten links: gewaehlte Power mit Symbol, Status (Bereit / Aktiv) und Cooldown-Balken.
 * Gezeichnet nur mit GuiGraphics, laeuft pro Frame ohne Speicherzuweisung ausser dem Anzeigetext.
 */
@OnlyIn(Dist.CLIENT)
public final class PowerHud implements IGuiOverlay {
    private static final int BOX_W = 118;
    private static final int BOX_H = 26;

    @Override
    public void render(ForgeGui gui, GuiGraphics gg, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen instanceof ChatScreen) {
            return;
        }
        int x = 8;
        int y = screenHeight - BOX_H - 8;

        Power power = ClientPowerState.getSelectedPower();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        if (power == null) {
            gg.fill(x, y, x + BOX_W, y + BOX_H, 0x78000000);
            outline(gg, x, y, BOX_W, BOX_H, 0x60808080);
            Component hint = Component.translatable("hud.animepowers.none",
                    ClientSetup.POWER_WHEEL_KEY.getTranslatedKeyMessage());
            gg.drawString(mc.font, hint, x + 6, y + (BOX_H - 8) / 2, 0xFFC0C0C0, true);
            RenderSystem.disableBlend();
            return;
        }

        boolean active = ClientPowerState.isLocalPowerActive()
                && ClientPowerState.getActivePower(mc.player.getUUID()) == power;
        int remaining = ClientPowerState.getCooldownRemaining();
        boolean cooling = !active && remaining > 0;
        int rgb = power.getColor();

        // Rahmen: leuchtet pulsierend, solange die Power aktiv ist
        int borderAlpha = 0xA0;
        if (active) {
            borderAlpha = 0xA0 + (int) (0x5F * (0.5F + 0.5F * Mth.sin(Util.getMillis() / 180.0F)));
        } else if (cooling) {
            borderAlpha = 0x70;
        }
        gg.fill(x, y, x + BOX_W, y + BOX_H, 0xA0100604);
        outline(gg, x, y, BOX_W, BOX_H, (borderAlpha << 24) | rgb);

        // Symbol
        float shade = cooling ? 0.55F : 1.0F;
        gg.setColor(shade, shade, shade, 1.0F);
        gg.blit(power.getIcon(), x + 3, y + 3, 20, 20, 0.0F, 0.0F, 32, 32, 32, 32);
        gg.setColor(1.0F, 1.0F, 1.0F, 1.0F);

        // Name und Status
        gg.drawString(mc.font, power.getName(), x + 27, y + 4, 0xFFFFFFFF, true);

        int statusColor;
        Component status;
        if (active) {
            status = Component.translatable("hud.animepowers.active");
            statusColor = 0xFFFFC060;
        } else if (cooling) {
            status = Component.translatable("hud.animepowers.cooldown",
                    String.format(Locale.ROOT, "%.1f", remaining / 20.0D));
            statusColor = 0xFFFF7060;
        } else {
            status = Component.translatable("hud.animepowers.ready");
            statusColor = 0xFF80E080;
        }
        gg.drawString(mc.font, status, x + 27, y + 15, statusColor, true);

        // Cooldown-Balken am unteren Rand (laeuft leer, bis die Power wieder bereit ist)
        if (cooling && power.getCooldownTicks() > 0) {
            float fraction = Mth.clamp(remaining / (float) power.getCooldownTicks(), 0.0F, 1.0F);
            int barW = BOX_W - 2;
            gg.fill(x + 1, y + BOX_H - 3, x + 1 + barW, y + BOX_H - 1, 0x80000000);
            gg.fill(x + 1, y + BOX_H - 3, x + 1 + (int) (barW * fraction), y + BOX_H - 1, 0xFFFF6030);
        }
        RenderSystem.disableBlend();
    }

    private static void outline(GuiGraphics gg, int x, int y, int w, int h, int argb) {
        gg.fill(x, y, x + w, y + 1, argb);
        gg.fill(x, y + h - 1, x + w, y + h, argb);
        gg.fill(x, y + 1, x + 1, y + h - 1, argb);
        gg.fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
    }
}
