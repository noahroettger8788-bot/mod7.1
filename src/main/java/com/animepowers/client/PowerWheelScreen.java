package com.animepowers.client;

import com.animepowers.network.ModNetwork;
import com.animepowers.network.SelectPowerPacket;
import com.animepowers.power.Power;
import com.animepowers.power.PowerRegistry;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Das Power Wheel: ein Radial-Menue, in dem die Maus per Winkel ein Segment waehlt.
 *
 * Bedienung (beides ist moeglich):
 *  - Taste HALTEN, Maus zu einem Segment bewegen, Taste LOSLASSEN = Power gewaehlt.
 *  - Taste nur ANTIPPEN (kurzer Tipp): das Rad bleibt offen, Segment ANKLICKEN waehlt (Esc oder Taste erneut schliesst).
 *
 * Technische Entscheidung: Das Rad ist ein Screen (kein HUD-Overlay), weil Minecraft nur dann den Mauszeiger freigibt
 * und Maus/Tastatur sauber vom Spiel trennt. Die Maus startet dabei automatisch in der Mitte. Der Screen pausiert das Spiel nicht.
 */
@OnlyIn(Dist.CLIENT)
public class PowerWheelScreen extends Screen {
    private static final float OPEN_SECONDS = 0.18F;
    private static final float CLOSE_SECONDS = 0.14F;
    /** Kuerzer als das = Antippen (Rad bleibt offen, Klick-Modus). */
    private static final long TAP_MS = 220L;

    private static final int BASE_ARGB_INNER = 0xC8260A08;
    private static final int BASE_ARGB_OUTER = 0xC84A1608;
    private static final int LOCKED_ARGB_INNER = 0xB41A1A20;
    private static final int LOCKED_ARGB_OUTER = 0xB4302F38;

    private final List<Power> powers = new ArrayList<>(PowerRegistry.all());
    private final float[] hover = new float[powers.size()];

    private float anim;
    private boolean closing;
    private int hovered = -1;
    private boolean keyHeld;
    private long openedAt = -1L;
    private long lastFrame;

    public PowerWheelScreen() {
        super(Component.translatable("screen.animepowers.power_wheel"));
    }

    @Override
    protected void init() {
        if (openedAt < 0L) {
            openedAt = Util.getMillis();
            lastFrame = openedAt;
        }
        // Haelt der Spieler die Taste beim Oeffnen noch? Dann gilt "Loslassen waehlt".
        keyHeld = isWheelKeyDown();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ Eingabe

    private boolean isWheelKeyDown() {
        InputConstants.Key key = ClientSetup.POWER_WHEEL_KEY.getKey();
        long window = minecraft.getWindow().getWindow();
        if (key.getType() == InputConstants.Type.KEYSYM) {
            return InputConstants.isKeyDown(window, key.getValue());
        }
        if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
        }
        return false;
    }

    private double guiMouseX() {
        return minecraft.mouseHandler.xpos() * (double) width / (double) minecraft.getWindow().getScreenWidth();
    }

    private double guiMouseY() {
        return minecraft.mouseHandler.ypos() * (double) height / (double) minecraft.getWindow().getScreenHeight();
    }

    private float outerRadius() {
        return Mth.clamp(Math.min(width, height) * 0.36F, 70.0F, 140.0F);
    }

    private float innerRadius() {
        return outerRadius() * 0.42F;
    }

    private int segmentAtMouse(double mx, double my) {
        // Totzone: kleiner als der Innenkreis, damit die Mitte "nichts gewaehlt" bedeutet
        return WheelMath.segmentAt(powers.size(), mx - width / 2.0D, my - height / 2.0D, innerRadius() * 0.55D);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (ClientSetup.POWER_WHEEL_KEY.matches(keyCode, scanCode)) {
            // Waehrend die Taste noch gehalten wird, kommen Wiederholungen: ignorieren.
            if (!keyHeld) {
                startClosing();
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyHeld && ClientSetup.POWER_WHEEL_KEY.matches(keyCode, scanCode)) {
            onWheelKeyReleased();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (keyHeld && ClientSetup.POWER_WHEEL_KEY.matchesMouse(button)) {
            onWheelKeyReleased();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void onWheelKeyReleased() {
        keyHeld = false;
        if (closing) {
            return;
        }
        int idx = segmentAtMouse(guiMouseX(), guiMouseY());
        boolean quickTap = Util.getMillis() - openedAt < TAP_MS;
        if (idx < 0) {
            if (!quickTap) {
                startClosing(); // lange gehalten, aber nichts angepeilt: abbrechen
            }
            return; // kurzer Tipp: Rad bleibt offen (Klick-Modus)
        }
        choose(idx, true);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (closing) {
            return true;
        }
        if (button == 0) {
            int idx = segmentAtMouse(mouseX, mouseY);
            if (idx >= 0) {
                choose(idx, false);
            } else {
                startClosing();
            }
            return true;
        }
        if (button == 1) {
            startClosing();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Waehlt ein Segment. Gesperrte Segmente zeigen nur eine Meldung. */
    private void choose(int idx, boolean closeIfLocked) {
        Power power = powers.get(idx);
        if (!power.isPlayable()) {
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(Component.translatable("message.animepowers.locked"), true);
            }
            if (closeIfLocked) {
                startClosing();
            }
            return;
        }
        // Der Server prueft die Auswahl und schickt den echten Zustand zurueck (PowerSyncPacket)
        ModNetwork.CHANNEL.sendToServer(new SelectPowerPacket(power.getId()));
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        startClosing();
    }

    private void startClosing() {
        closing = true;
    }

    @Override
    public void onClose() {
        // Esc: weich ausblenden statt sofort schliessen
        startClosing();
    }

    @Override
    public void tick() {
        if (closing && anim <= 0.0F) {
            minecraft.setScreen(null);
        }
    }

    // ------------------------------------------------------------------ Zeichnen

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        float dt = Math.min(0.1F, (now - lastFrame) / 1000.0F);
        lastFrame = now;
        anim = Mth.clamp(anim + (closing ? -dt / CLOSE_SECONDS : dt / OPEN_SECONDS), 0.0F, 1.0F);

        int n = powers.size();
        if (!closing) {
            hovered = segmentAtMouse(guiMouseX(), guiMouseY());
        }
        for (int i = 0; i < n; i++) {
            float target = (i == hovered && !closing) ? 1.0F : 0.0F;
            hover[i] += (target - hover[i]) * Math.min(1.0F, dt * 18.0F);
        }

        float ease = 1.0F - (1.0F - anim) * (1.0F - anim) * (1.0F - anim); // easeOutCubic
        float cx = width / 2.0F;
        float cy = height / 2.0F;
        float outer = outerRadius();
        float inner = innerRadius();

        // abgedunkelter Hintergrund
        int dim = (int) (0x78 * ease);
        if (dim > 0) {
            gg.fill(0, 0, width, height, dim << 24);
        }
        if (ease <= 0.01F) {
            return;
        }

        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        gg.pose().pushPose();
        float scale = 0.82F + 0.18F * ease;
        gg.pose().translate(cx, cy, 0.0F);
        gg.pose().scale(scale, scale, 1.0F);
        gg.pose().translate(-cx, -cy, 0.0F);
        Matrix4f m = gg.pose().last().pose();

        float time = now / 1000.0F;
        drawGlow(m, cx, cy, outer, ease, time);
        drawSegments(m, cx, cy, inner, outer, ease);
        drawCenter(m, cx, cy, inner, ease);
        drawEmbers(gg, cx, cy, outer, ease, time);

        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();

        drawContents(gg, cx, cy, inner, outer, ease);
        gg.pose().popPose();
    }

    private void drawGlow(Matrix4f m, float cx, float cy, float outer, float ease, float time) {
        float pulse = 0.5F + 0.5F * Mth.sin(time * 2.4F);
        int a = (int) ((60 + 40 * pulse) * ease);
        strip(m, cx, cy, outer + 1.0F, outer + 14.0F, 0.0F, (float) WheelMath.TWO_PI, 72,
                argb(a, 0xFF, 0x6A, 0x10), argb(0, 0xFF, 0x30, 0x00));
        // feiner Innenring
        strip(m, cx, cy, innerRadius() - 3.0F, innerRadius() - 1.0F, 0.0F, (float) WheelMath.TWO_PI, 72,
                argb((int) (170 * ease), 0xFF, 0x9A, 0x30), argb((int) (170 * ease), 0xFF, 0x9A, 0x30));
    }

    private void drawSegments(Matrix4f m, float cx, float cy, float inner, float outer, float ease) {
        int n = powers.size();
        if (n == 0) {
            return;
        }
        float seg = (float) (WheelMath.TWO_PI / n);
        float gap = n > 1 ? 0.045F : 0.0F;
        Power selected = ClientPowerState.getSelectedPower();
        for (int i = 0; i < n; i++) {
            Power p = powers.get(i);
            float h = hover[i];
            float center = (float) WheelMath.centerAngle(i, n);
            float a0 = center - seg / 2.0F + gap / 2.0F;
            float a1 = center + seg / 2.0F - gap / 2.0F;
            int steps = Math.max(4, (int) Math.ceil((a1 - a0) / 0.07F));
            float rOut = outer + 7.0F * h;

            int inCol;
            int outCol;
            if (p.isPlayable()) {
                int rgb = p.getColor();
                inCol = lerpArgb(BASE_ARGB_INNER, withAlpha(darken(rgb, 0.55F), 0xE6), h);
                outCol = lerpArgb(BASE_ARGB_OUTER, withAlpha(rgb, 0xF2), h);
            } else {
                inCol = lerpArgb(LOCKED_ARGB_INNER, 0xB4262630, h * 0.5F);
                outCol = lerpArgb(LOCKED_ARGB_OUTER, 0xB43C3B46, h * 0.5F);
            }
            inCol = scaleAlpha(inCol, ease);
            outCol = scaleAlpha(outCol, ease);
            strip(m, cx, cy, inner, rOut, a0, a1, steps, inCol, outCol);

            // Markierung der aktuell gewaehlten Power: leuchtender Aussenrand
            if (selected != null && selected.getId().equals(p.getId())) {
                int edge = withAlpha(brighten(p.getColor(), 0.35F), (int) (255 * ease));
                strip(m, cx, cy, rOut, rOut + 3.0F, a0, a1, steps, edge, edge);
            }
        }
    }

    private void drawCenter(Matrix4f m, float cx, float cy, float inner, float ease) {
        float r = inner - 6.0F;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        int centerCol = scaleAlpha(0xE0140605, ease);
        int rimCol = scaleAlpha(0xE0301008, ease);
        b.vertex(m, cx, cy, 0.0F).color(red(centerCol), green(centerCol), blue(centerCol), alpha(centerCol)).endVertex();
        int steps = 48;
        for (int i = 0; i <= steps; i++) {
            float a = (float) (WheelMath.TWO_PI * i / steps);
            b.vertex(m, cx + Mth.cos(a) * r, cy + Mth.sin(a) * r, 0.0F)
                    .color(red(rimCol), green(rimCol), blue(rimCol), alpha(rimCol)).endVertex();
        }
        Tesselator.getInstance().end();
    }

    private void drawEmbers(GuiGraphics gg, float cx, float cy, float outer, float ease, float time) {
        for (int i = 0; i < 14; i++) {
            float speed = 0.10F + 0.08F * ((i * 37) % 7) / 7.0F;
            float phase = (time * speed + i * 0.173F) % 1.0F;
            float ang = i * 2.399F;
            float rad = outer * (0.35F + 0.8F * (((i * 53) % 11) / 11.0F));
            float x = cx + Mth.cos(ang) * rad + Mth.sin(time * 1.3F + i) * 4.0F;
            float y = cy + Mth.sin(ang) * rad - phase * 34.0F + 12.0F;
            int a = (int) (200 * Mth.sin(phase * (float) Math.PI) * ease);
            if (a > 4) {
                int ix = (int) x;
                int iy = (int) y;
                gg.fill(ix, iy, ix + 2, iy + 2, argb(a, 0xFF, 0xB0 - (i % 4) * 20, 0x30));
            }
        }
    }

    /** Symbole, Namen und Texte (nach dem Rad, im selben skalierten Koordinatensystem). */
    private void drawContents(GuiGraphics gg, float cx, float cy, float inner, float outer, float ease) {
        int n = powers.size();
        Power selected = ClientPowerState.getSelectedPower();
        float rMid = (inner + outer) / 2.0F + 1.0F;
        int textAlpha = Math.max(5, (int) (255 * ease));

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (int i = 0; i < n; i++) {
            Power p = powers.get(i);
            float h = hover[i];
            float ang = (float) WheelMath.centerAngle(i, n);
            float px = cx + Mth.cos(ang) * (rMid + 3.0F * h);
            float py = cy + Mth.sin(ang) * (rMid + 3.0F * h);
            int size = 28 + (int) (6.0F * h);

            float shade = p.isPlayable() ? 1.0F : 0.5F;
            gg.setColor(shade, shade, shade, ease);
            gg.blit(p.getIcon(), (int) (px - size / 2.0F), (int) (py - size / 2.0F) - 5, size, size,
                    0.0F, 0.0F, 32, 32, 32, 32);
            gg.setColor(1.0F, 1.0F, 1.0F, 1.0F);

            int color = p.isPlayable() ? 0xFFFFFF : 0xA0A0A8;
            drawFitted(gg, p.getName(), px, py + size / 2.0F - 2.0F, (outer - inner) * 0.95F,
                    (textAlpha << 24) | color);
        }
        RenderSystem.disableBlend();

        // Mitte: Name der angepeilten Power, sonst die gewaehlte Power
        Component line1;
        Component line2;
        int color1;
        float cw = (inner - 6.0F) * 1.7F;
        if (hovered >= 0 && hovered < n) {
            Power p = powers.get(hovered);
            line1 = p.getName();
            color1 = brighten(p.getColor(), 0.3F);
            if (!p.isPlayable()) {
                line2 = Component.translatable("wheel.animepowers.locked");
            } else if (selected != null && selected.getId().equals(p.getId())) {
                line2 = Component.translatable("wheel.animepowers.selected");
            } else {
                line2 = Component.translatable("wheel.animepowers.choose");
            }
        } else if (selected != null) {
            line1 = selected.getName();
            color1 = brighten(selected.getColor(), 0.3F);
            line2 = Component.translatable("wheel.animepowers.selected");
        } else {
            line1 = Component.translatable("wheel.animepowers.none_selected");
            color1 = 0xFFC878;
            line2 = Component.translatable("screen.animepowers.power_wheel");
        }
        drawFitted(gg, line1, cx, cy - 9.0F, cw, (textAlpha << 24) | (color1 & 0xFFFFFF));
        drawFitted(gg, line2, cx, cy + 4.0F, cw, (Math.max(5, (int) (200 * ease)) << 24) | 0xC8C8C8);
    }

    /** Zentrierter Text, der bei Bedarf verkleinert wird, damit er in maxWidth passt. */
    private void drawFitted(GuiGraphics gg, Component text, float cx, float y, float maxWidth, int argb) {
        int w = font.width(text);
        float s = 1.0F;
        if (w > maxWidth && w > 0) {
            s = Math.max(0.5F, maxWidth / w);
        }
        gg.pose().pushPose();
        gg.pose().translate(cx, y, 0.0F);
        gg.pose().scale(s, s, 1.0F);
        gg.drawString(font, text, -w / 2, 0, argb, true);
        gg.pose().popPose();
    }

    // ------------------------------------------------------------------ Zeichen-Helfer

    /** Ringsegment als Dreiecksstreifen mit Farbverlauf von innen nach aussen. Winkel in Radiant (Bildschirmwinkel). */
    private static void strip(Matrix4f m, float cx, float cy, float rIn, float rOut, float a0, float a1, int steps,
                              int colIn, int colOut) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= steps; i++) {
            float a = a0 + (a1 - a0) * i / steps;
            float c = Mth.cos(a);
            float s = Mth.sin(a);
            b.vertex(m, cx + c * rIn, cy + s * rIn, 0.0F)
                    .color(red(colIn), green(colIn), blue(colIn), alpha(colIn)).endVertex();
            b.vertex(m, cx + c * rOut, cy + s * rOut, 0.0F)
                    .color(red(colOut), green(colOut), blue(colOut), alpha(colOut)).endVertex();
        }
        Tesselator.getInstance().end();
    }

    private static int alpha(int c) {
        return c >>> 24;
    }

    private static int red(int c) {
        return (c >> 16) & 0xFF;
    }

    private static int green(int c) {
        return (c >> 8) & 0xFF;
    }

    private static int blue(int c) {
        return c & 0xFF;
    }

    private static int argb(int a, int r, int g, int b) {
        return (Mth.clamp(a, 0, 255) << 24) | (r << 16) | (g << 8) | b;
    }

    private static int withAlpha(int rgb, int a) {
        return (Mth.clamp(a, 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static int scaleAlpha(int argb, float f) {
        return withAlpha(argb, (int) (alpha(argb) * f));
    }

    private static int darken(int rgb, float f) {
        return ((int) (red(rgb) * f) << 16) | ((int) (green(rgb) * f) << 8) | (int) (blue(rgb) * f);
    }

    private static int brighten(int rgb, float f) {
        int r = red(rgb) + (int) ((255 - red(rgb)) * f);
        int g = green(rgb) + (int) ((255 - green(rgb)) * f);
        int b = blue(rgb) + (int) ((255 - blue(rgb)) * f);
        return (r << 16) | (g << 8) | b;
    }

    private static int lerpArgb(int from, int to, float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return argb(
                (int) Mth.lerp(t, alpha(from), alpha(to)),
                (int) Mth.lerp(t, red(from), red(to)),
                (int) Mth.lerp(t, green(from), green(to)),
                (int) Mth.lerp(t, blue(from), blue(to)));
    }
}
