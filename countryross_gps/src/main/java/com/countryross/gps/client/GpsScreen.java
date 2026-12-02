package com.countryross.gps.client;

import com.countryross.gps.CountryRossGps;
import com.countryross.gps.GpsConfig;
import com.countryross.gps.client.map.MapStore;
import com.countryross.gps.client.map.MapTextures;
import com.countryross.gps.client.waypoint.WaypointCreateScreen;
import com.countryross.gps.client.waypoint.WaypointListScreen;
import com.countryross.gps.client.waypoint.WaypointStore;
import com.countryross.gps.client.waypoint.WaypointUtil;
import com.countryross.gps.waypoint.Waypoint;
import com.countryross.gps.waypoint.WaypointColors;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * Tela do GPS: aparelho que desliza para dentro da tela, inicializa (busca de satelites), e mostra o terreno
 * ja descoberto em verde com curvas de nivel, com a setinha preta do jogador e um radar discreto.
 */
public class GpsScreen extends Screen {
    private static final ResourceLocation ARROW =
            new ResourceLocation(CountryRossGps.MODID, "textures/gui/arrow.png");

    private static final int COL_BODY_OUTER = 0xFF1C1F18;
    private static final int COL_BODY = 0xFF2E3328;
    private static final int COL_BEZEL = 0xFF0A0D09;
    private static final int COL_SCREEN = 0xFF0F2A12;
    private static final int COL_TEXT = 0xFF9BD17A;
    private static final int COL_TEXT_DIM = 0xFF5F8A4A;
    private static final int COL_OK = 0xFF3FA83F;
    private static final int COL_WARN = 0xFFD0603C;

    // linha do tempo da abertura (ms)
    private static final long SLIDE_MS = 260;
    private static final long BOOT_START = 260;
    private static final long BOOT_END = 1500;
    private static final long FADE_MS = 450;
    private static final long CLOSE_MS = 200;

    // zoom (pixels de tela por bloco): 0.125 mostra ~2000 blocos de largura
    private static final double MIN_ZOOM = 0.125;
    private static final double MAX_ZOOM = 8.0;

    private int devX, devW, devH, mapX, mapW, mapH;
    private int baseDevY, baseMapY, devY, mapY;

    private double viewX, viewZ;
    private double zoom;
    private boolean follow = true;
    private boolean viewInit = false;

    private final long openTime = System.currentTimeMillis();
    private final boolean bootEnabled;
    private long revealAt;
    private final boolean[] beeped = new boolean[4];
    private boolean openTick, chimed;
    private boolean closing, closeSound2;
    private long closeStart;
    private long lastZoomSound;

    public GpsScreen() {
        super(Component.literal("CountryRoss GPS"));
        this.bootEnabled = GpsConfig.bootAnimation();
        this.revealAt = bootEnabled ? BOOT_END : SLIDE_MS;
        this.zoom = GpsConfig.defaultZoom();
        if (!bootEnabled) {
            chimed = true;
            for (int i = 0; i < beeped.length; i++) beeped[i] = true;
        }
    }

    @Override
    protected void init() {
        devH = Math.min(this.height - 12, 380);
        devW = Math.min(this.width - 12, (int) (devH * 0.78));
        devX = (this.width - devW) / 2;
        baseDevY = (this.height - devH) / 2;
        mapX = devX + 12;
        baseMapY = baseDevY + 26;
        mapW = devW - 24;
        mapH = devH - 26 - 56;
        devY = baseDevY;
        mapY = baseMapY;
        LocalPlayer p = this.minecraft != null ? this.minecraft.player : null;
        if (!viewInit && p != null) {
            viewX = p.getX();
            viewZ = p.getZ();
            viewInit = true;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private boolean isBooting() {
        return System.currentTimeMillis() - openTime < revealAt;
    }

    private static float easeOut(float x) {
        float inv = 1f - x;
        return 1f - inv * inv * inv;
    }

    // ------------------------------------------------------------------ coordenadas

    private double sx(double wx) {
        return mapX + mapW / 2.0 + (wx - viewX) * zoom;
    }

    private double sz(double wz) {
        return mapY + mapH / 2.0 + (wz - viewZ) * zoom;
    }

    // ------------------------------------------------------------------ desenho

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        LocalPlayer player = this.minecraft != null ? this.minecraft.player : null;
        if (player == null) return;

        long now = System.currentTimeMillis();
        long t = now - openTime;

        // deslizar para dentro / para fora
        int offMax = this.height - baseDevY;
        float slide;
        if (closing) {
            slide = easeOut(Mth.clamp((now - closeStart) / (float) CLOSE_MS, 0f, 1f));
            if (now - closeStart >= CLOSE_MS) {
                this.minecraft.setScreen(null);
                return;
            }
        } else {
            slide = 1f - easeOut(Mth.clamp(t / (float) SLIDE_MS, 0f, 1f));
        }
        int off = (int) (slide * offMax);
        devY = baseDevY + off;
        mapY = baseMapY + off;

        playTimedSounds(now, t);

        boolean booting = t < revealAt;
        float fade = Mth.clamp((t - revealAt) / (float) FADE_MS, 0f, 1f);
        boolean overworld = player.level().dimension() == Level.OVERWORLD;

        double px = Mth.lerp(partialTick, player.xo, player.getX());
        double pz = Mth.lerp(partialTick, player.zo, player.getZ());
        if (follow) {
            viewX = px;
            viewZ = pz;
        }

        this.renderBackground(g);
        drawBody(g, overworld, now, mouseX, mouseY);

        g.enableScissor(mapX, mapY, mapX + mapW, mapY + mapH);
        g.fill(mapX, mapY, mapX + mapW, mapY + mapH, COL_SCREEN);
        if (booting) {
            drawBoot(g, t, now);
        } else if (!overworld) {
            drawNoSignal(g, now);
        } else {
            MapTextures.uploadDirty();
            if (GpsConfig.showGrid()) drawGrid(g);
            drawTerrain(g);
            double ax = Mth.clamp(sx(px), mapX + 8, mapX + mapW - 8);
            double ay = Mth.clamp(sz(pz), mapY + 8, mapY + mapH - 8);
            drawWaypoints(g, ax, ay, now);
            drawRadar(g, ax, ay, now);
            drawOtherPlayers(g, player, partialTick);
            drawArrow(g, ax, ay, Mth.lerp(partialTick, player.yRotO, player.getYRot()));
            drawCompass(g);
            drawScale(g);
            drawDestinationBox(g, px, pz);
        }
        if (!booting && fade < 1f) {
            int a = (int) ((1f - fade) * 255f);
            g.fill(mapX, mapY, mapX + mapW, mapY + mapH, a << 24);
        }
        g.disableScissor();

        if (GpsConfig.scanlines()) {
            for (int yy = mapY; yy < mapY + mapH; yy += 2) {
                g.fill(mapX, yy, mapX + mapW, yy + 1, 0x14000000);
            }
        }

        if (bootEnabled && !booting && t - revealAt < 900 && (now / 150) % 2 == 0) {
            g.drawCenteredString(this.font, Component.translatable("gui.countryross_gps.signal_acquired"), mapX + mapW / 2, mapY + mapH - 40, COL_OK);
        }

        drawReadout(g, player, overworld, now, hoverButton(mouseX, mouseY));
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void playTimedSounds(long now, long t) {
        if (closing) {
            if (!closeSound2 && now - closeStart > 110) {
                closeSound2 = true;
                GpsSounds.play(GpsSounds.BEEP, 0.6f);
            }
            return;
        }
        if (!openTick) {
            openTick = true;
            GpsSounds.play(GpsSounds.TICK, 1.0f);
        }
        float[] pitches = {0.8f, 0.95f, 1.1f, 1.3f};
        for (int i = 0; i < beeped.length; i++) {
            if (!beeped[i] && t >= BOOT_START + i * 250L && t < revealAt) {
                beeped[i] = true;
                GpsSounds.play(GpsSounds.BEEP, pitches[i]);
            }
        }
        if (!chimed && t >= revealAt) {
            chimed = true;
            GpsSounds.play(GpsSounds.CHIME, 1.4f);
        }
    }

    private void skipBoot() {
        long t = System.currentTimeMillis() - openTime;
        if (t < revealAt) revealAt = Math.max(t, SLIDE_MS);
        for (int i = 0; i < beeped.length; i++) beeped[i] = true;
    }

    private void drawBody(GuiGraphics g, boolean signal, long now, int mouseX, int mouseY) {
        g.fill(devX, devY, devX + devW, devY + devH, COL_BODY_OUTER);
        g.fill(devX + 2, devY + 2, devX + devW - 2, devY + devH - 2, COL_BODY);
        g.fill(mapX - 4, mapY - 4, mapX + mapW + 4, mapY + mapH + 4, COL_BEZEL);

        g.drawString(this.font, "COUNTRYROSS GPS", devX + 12, devY + 9, COL_TEXT, false);

        boolean blink = (now / 500) % 2 == 0;
        int led = signal ? 0xFF58E04F : (blink ? 0xFF9A3A22 : 0xFF3A1A12);
        g.fill(devX + devW - 20, devY + 9, devX + devW - 12, devY + 17, COL_BODY_OUTER);
        g.fill(devX + devW - 19, devY + 10, devX + devW - 13, devY + 16, led);

        drawButtons(g, mouseX, mouseY);
    }

    private void drawBoot(GuiGraphics g, long t, long now) {
        long bt = t - BOOT_START;
        int x = mapX + 8;
        int y = mapY + 10;
        if (bt > 0) g.drawString(this.font, "COUNTRYROSS GPS", x, y, COL_TEXT, false);
        if (bt > 250) g.drawString(this.font, Component.translatable("gui.countryross_gps.boot.system"), x, y + 12, COL_TEXT_DIM, false);
        if (bt > 500) g.drawString(this.font, Component.translatable("gui.countryross_gps.boot.memory"), x, y + 24, COL_TEXT_DIM, false);
        if (bt > 750) {
            String dots = ".".repeat((int) ((bt / 250) % 4));
            g.drawString(this.font, Component.translatable("gui.countryross_gps.boot.searching").append(Component.literal(dots)), x, y + 40, COL_TEXT, false);
            float prog = Mth.clamp((bt - 750) / (float) (BOOT_END - BOOT_START - 750), 0f, 1f);
            int bw = mapW - 16;
            g.fill(x, y + 54, x + bw, y + 62, 0xFF1C3A1E);
            g.fill(x + 1, y + 55, x + 1 + (int) ((bw - 2) * prog), y + 61, COL_OK);
            g.drawString(this.font, Component.translatable("gui.countryross_gps.boot.sat", (int) (prog * 8)), x, y + 66, COL_TEXT_DIM, false);
        }
        if ((now / 400) % 2 == 0) g.fill(x, y + 84, x + 6, y + 86, COL_TEXT);
    }

    private void drawNoSignal(GuiGraphics g, long now) {
        java.util.Random rnd = new java.util.Random(now / 90);
        int cell = 6;
        for (int yy = mapY; yy < mapY + mapH; yy += cell) {
            for (int xx = mapX; xx < mapX + mapW; xx += cell) {
                if (rnd.nextInt(100) < 38) {
                    int a = 0x20 + rnd.nextInt(0x50);
                    g.fill(xx, yy, Math.min(xx + cell, mapX + mapW), Math.min(yy + cell, mapY + mapH),
                            (a << 24) | 0x3FA83F);
                }
            }
        }
        int cy = mapY + mapH / 2;
        g.fill(mapX + 10, cy - 18, mapX + mapW - 10, cy + 18, 0xCC0A180B);
        g.drawCenteredString(this.font, Component.translatable("gui.countryross_gps.no_signal"), mapX + mapW / 2, cy - 12,
                (now / 400) % 2 == 0 ? COL_WARN : COL_OK);
        g.drawCenteredString(this.font, Component.translatable("gui.countryross_gps.out_of_range"), mapX + mapW / 2, cy + 2, COL_TEXT_DIM);
    }

    private void drawGrid(GuiGraphics g) {
        int step = zoom >= 1.0 ? 100 : (zoom >= 0.3 ? 500 : 1000);
        double left = viewX - (mapW / 2.0) / zoom;
        double right = viewX + (mapW / 2.0) / zoom;
        double top = viewZ - (mapH / 2.0) / zoom;
        double bottom = viewZ + (mapH / 2.0) / zoom;
        for (long x = (long) Math.floor(left / step) * step; x <= right; x += step) {
            int s = (int) sx(x);
            g.fill(s, mapY, s + 1, mapY + mapH, 0x303F8F3F);
        }
        for (long z = (long) Math.floor(top / step) * step; z <= bottom; z += step) {
            int s = (int) sz(z);
            g.fill(mapX, s, mapX + mapW, s + 1, 0x303F8F3F);
        }
    }

    private void drawTerrain(GuiGraphics g) {
        int rs = MapTextures.SIZE;
        double left = viewX - (mapW / 2.0) / zoom;
        double right = viewX + (mapW / 2.0) / zoom;
        double top = viewZ - (mapH / 2.0) / zoom;
        double bottom = viewZ + (mapH / 2.0) / zoom;
        int rx0 = Math.floorDiv((int) Math.floor(left), rs);
        int rx1 = Math.floorDiv((int) Math.floor(right), rs);
        int rz0 = Math.floorDiv((int) Math.floor(top), rs);
        int rz1 = Math.floorDiv((int) Math.floor(bottom), rs);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (int rz = rz0; rz <= rz1; rz++) {
            for (int rx = rx0; rx <= rx1; rx++) {
                MapTextures.Reg reg = MapTextures.get(rx, rz);
                if (reg == null) continue;
                PoseStack pose = g.pose();
                pose.pushPose();
                pose.translate((float) sx((double) rx * rs), (float) sz((double) rz * rs), 0f);
                pose.scale((float) zoom, (float) zoom, 1f);
                g.blit(reg.loc, 0, 0, rs, rs, 0f, 0f, rs, rs, rs, rs);
                pose.popPose();
            }
        }
        RenderSystem.disableBlend();
    }

    /** Anel pontilhado do alcance, varredura de radar e pulso ao redor da setinha. */
    private void drawRadar(GuiGraphics g, double ax, double ay, long now) {
        double range = GpsConfig.revealRadius() * zoom;
        for (int a = 0; a < 360; a += 6) {
            double rad = Math.toRadians(a);
            int x = (int) (ax + Math.cos(rad) * range);
            int y = (int) (ay + Math.sin(rad) * range);
            g.fill(x, y, x + 1, y + 1, 0x663FA83F);
        }
        if (!GpsConfig.radarEffect()) return;

        double base = (now % 3200) / 3200.0 * 360.0;
        for (int i = 0; i < 6; i++) {
            double rad = Math.toRadians(base - i * 5.0);
            int color = ((0x70 - i * 0x12) << 24) | 0x7CFF6A;
            for (double d = 8; d < range; d += 2) {
                int x = (int) (ax + Math.cos(rad) * d);
                int y = (int) (ay + Math.sin(rad) * d);
                g.fill(x, y, x + 1, y + 1, color);
            }
        }

        double p = (now % 2000) / 2000.0;
        double pr = 6 + p * 16;
        int pc = ((int) ((1.0 - p) * 0xA0) << 24) | 0x7CFF6A;
        for (int a = 0; a < 360; a += 15) {
            double rad = Math.toRadians(a);
            int x = (int) (ax + Math.cos(rad) * pr);
            int y = (int) (ay + Math.sin(rad) * pr);
            g.fill(x, y, x + 1, y + 1, pc);
        }
    }

    private static final int[] SCALE_STEPS = {1, 2, 5, 10, 20, 50, 100, 200, 500, 1000, 2000, 5000};

    /** Indicador de norte no canto superior direito (o mapa sempre aponta o norte para cima). */
    private void drawCompass(GuiGraphics g) {
        int right = mapX + mapW - 5;
        int left = right - 19;
        int top = mapY + 5;
        int bottom = top + 25;
        g.fill(left, top, right, bottom, 0xAA0A180B);
        g.fill(left, top, right, top + 1, 0xFF1E4A22);
        g.fill(left, bottom - 1, right, bottom, 0xFF1E4A22);
        g.fill(left, top, left + 1, bottom, 0xFF1E4A22);
        g.fill(right - 1, top, right, bottom, 0xFF1E4A22);
        int cx = (left + right) / 2;
        g.drawCenteredString(this.font, "N", cx, top + 3, COL_TEXT);
        for (int i = 0; i < 6; i++) {
            g.fill(cx - i, top + 13 + i, cx + i + 1, top + 14 + i, COL_OK);
        }
    }

    /** Barra de escala no canto inferior esquerdo: 1 bloco = 1 metro. */
    private void drawScale(GuiGraphics g) {
        int nice = SCALE_STEPS[0];
        for (int step : SCALE_STEPS) {
            if (step * zoom <= 110) nice = step;
        }
        int w = Math.max(4, (int) (nice * zoom));
        String label = nice >= 1000 ? (nice / 1000) + " km" : nice + " m";
        int x0 = mapX + 9;
        int y = mapY + mapH - 9;
        g.fill(x0 - 4, y - 14, x0 + Math.max(w, this.font.width(label)) + 4, y + 6, 0xAA0A180B);
        g.drawString(this.font, label, x0, y - 12, COL_TEXT, false);
        g.fill(x0, y, x0 + w, y + 2, COL_TEXT);
        g.fill(x0, y - 3, x0 + 1, y + 2, COL_TEXT);
        g.fill(x0 + w - 1, y - 3, x0 + w, y + 2, COL_TEXT);
        g.fill(x0 + w / 2, y - 2, x0 + w / 2 + 1, y, COL_TEXT);
    }

    /**
     * Outros jogadores dentro do raio do GPS aparecem como um pontinho vermelho.
     * Somem se estiverem agachados (shift) ou invisiveis (pocao), e, com surfaceOnly, se estiverem em cavernas.
     */
    private void drawOtherPlayers(GuiGraphics g, LocalPlayer me, float partialTick) {
        if (!GpsConfig.showOtherPlayers() || this.minecraft == null || this.minecraft.level == null) return;
        ClientLevel level = this.minecraft.level;
        double range = GpsConfig.revealRadius();
        long now = System.currentTimeMillis();
        for (AbstractClientPlayer other : level.players()) {
            if (other == me || !other.isAlive() || other.isSpectator() || other.isInvisible() || other.isCrouching()) {
                continue;
            }
            double ox = Mth.lerp(partialTick, other.xo, other.getX());
            double oz = Mth.lerp(partialTick, other.zo, other.getZ());
            double dx = ox - me.getX();
            double dz = oz - me.getZ();
            if (dx * dx + dz * dz > range * range) continue;
            if (GpsConfig.surfaceOnly()) {
                int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, Mth.floor(ox), Mth.floor(oz));
                if (other.getY() < surface - 12) continue;
            }
            int dotX = (int) sx(ox);
            int dotY = (int) sz(oz);
            if (dotX < mapX + 2 || dotX > mapX + mapW - 3 || dotY < mapY + 2 || dotY > mapY + mapH - 3) continue;
            // pulso lento (1,8 s), com fase diferente para cada jogador
            long phase = (now + other.getId() * 311L) % 1800L;
            double f = 0.3 + 0.7 * (0.5 + 0.5 * Math.sin(phase / 1800.0 * 2.0 * Math.PI));
            int halo = ((int) (f * 0x30) << 24) | 0xE63232;
            int core = 0xFF000000 | ((int) (230 * f) << 16) | ((int) (50 * f) << 8) | (int) (50 * f);
            g.fill(dotX - 3, dotY - 3, dotX + 4, dotY + 4, halo);
            g.fill(dotX - 2, dotY - 2, dotX + 3, dotY + 3, 0xFF2A0A0A);
            g.fill(dotX - 1, dotY - 1, dotX + 2, dotY + 2, core);
        }
    }

    private void drawArrow(GuiGraphics g, double ax, double ay, float yaw) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(ax, ay, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(yaw + 180f));
        g.blit(ARROW, -8, -8, 0, 0, 16, 16, 16, 16);
        pose.popPose();
        RenderSystem.disableBlend();
    }

    private void drawReadout(GuiGraphics g, LocalPlayer p, boolean overworld, long now, int hoverBtn) {
        int y0 = mapY + mapH + 8;
        if (GpsConfig.showCoordinates()) {
            g.drawString(this.font,
                    "X " + (int) Math.floor(p.getX()) + "   Z " + (int) Math.floor(p.getZ())
                            + "   ALT " + (int) Math.floor(p.getY()),
                    mapX, y0, COL_TEXT, false);
        }
        if (overworld) {
            g.drawString(this.font, Component.translatable("gui.countryross_gps.signal_ok", MapStore.count()), mapX, y0 + 12, COL_OK, false);
        } else if ((now / 500) % 2 == 0) {
            g.drawString(this.font, Component.translatable("gui.countryross_gps.no_signal"), mapX, y0 + 12, COL_WARN, false);
        }
        Component hintText = hoverBtn >= 0 ? Component.translatable(BTN_KEYS[hoverBtn])
                : Component.translatable("gui.countryross_gps.hint");
        g.drawString(this.font, hintText, mapX, y0 + 24, hoverBtn >= 0 ? COL_TEXT : COL_TEXT_DIM, false);
    }

    // ------------------------------------------------------------------ waypoints e botoes

    private static final String[] BTN_KEYS = {
            "gui.countryross_gps.btn.add", "gui.countryross_gps.btn.list",
            "gui.countryross_gps.btn.clear", "gui.countryross_gps.btn.center"};

    private int[] buttonRect(int i) {
        return new int[]{devX + (devW - 98) / 2 + i * 26, devY + devH - 14, 20, 10};
    }

    private int hoverButton(double mx, double my) {
        if (closing) return -1;
        for (int i = 0; i < 4; i++) {
            int[] r = buttonRect(i);
            if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) return i;
        }
        return -1;
    }

    private void drawButtons(GuiGraphics g, int mouseX, int mouseY) {
        int hover = isBooting() ? -1 : hoverButton(mouseX, mouseY);
        for (int i = 0; i < 4; i++) {
            int[] r = buttonRect(i);
            g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], COL_BODY_OUTER);
            g.fill(r[0] + 1, r[1] + 1, r[0] + r[2] - 1, r[1] + r[3] - 1, i == hover ? 0xFF5A6650 : 0xFF3D4435);
            int cx = r[0] + r[2] / 2;
            int cy = r[1] + r[3] / 2;
            int ic = i == hover ? 0xFFD6F5B8 : COL_TEXT;
            switch (i) {
                case 0 -> { // +
                    g.fill(cx - 3, cy, cx + 4, cy + 1, ic);
                    g.fill(cx, cy - 3, cx + 1, cy + 4, ic);
                }
                case 1 -> { // lista
                    for (int k = -2; k <= 2; k += 2) g.fill(cx - 4, cy + k, cx + 5, cy + k + 1, ic);
                }
                case 2 -> { // x
                    for (int k = -3; k <= 3; k++) {
                        g.fill(cx + k, cy + k, cx + k + 1, cy + k + 1, ic);
                        g.fill(cx + k, cy - k, cx + k + 1, cy - k + 1, ic);
                    }
                }
                default -> { // mira
                    g.fill(cx - 1, cy - 1, cx + 2, cy + 2, ic);
                    g.fill(cx - 4, cy, cx - 2, cy + 1, ic);
                    g.fill(cx + 3, cy, cx + 5, cy + 1, ic);
                    g.fill(cx, cy - 4, cx + 1, cy - 2, ic);
                    g.fill(cx, cy + 3, cx + 1, cy + 5, ic);
                }
            }
        }
    }

    private boolean isOverworld() {
        return this.minecraft != null && this.minecraft.player != null
                && this.minecraft.player.level().dimension() == Level.OVERWORLD;
    }

    private boolean inMap(double mx, double my) {
        return mx >= mapX && mx < mapX + mapW && my >= mapY && my < mapY + mapH;
    }

    private void pressButton(int i) {
        LocalPlayer p = this.minecraft != null ? this.minecraft.player : null;
        if (p == null) return;
        switch (i) {
            case 0 -> {
                GpsSounds.play(GpsSounds.TICK, 1.4f);
                this.minecraft.setScreen(new WaypointCreateScreen(this, Mth.floor(p.getX()), Mth.floor(p.getY()),
                        Mth.floor(p.getZ())));
            }
            case 1 -> {
                GpsSounds.play(GpsSounds.TICK, 1.4f);
                this.minecraft.setScreen(new WaypointListScreen(this));
            }
            case 2 -> {
                WaypointStore.clearSelection();
                GpsSounds.play(GpsSounds.BEEP, 0.7f);
            }
            default -> {
                follow = true;
                GpsSounds.play(GpsSounds.BEEP, 1.2f);
            }
        }
    }

    /** Botao direito no mapa: cria um waypoint naquele ponto. */
    private void openCreateAtMap(double mouseX, double mouseY) {
        LocalPlayer p = this.minecraft.player;
        int x = Mth.floor(viewX + (mouseX - (mapX + mapW / 2.0)) / zoom);
        int z = Mth.floor(viewZ + (mouseY - (mapY + mapH / 2.0)) / zoom);
        int y = MapStore.topHeight(x, z, Mth.floor(p.getY()));
        GpsSounds.play(GpsSounds.TICK, 1.4f);
        this.minecraft.setScreen(new WaypointCreateScreen(this, x, y, z));
    }

    /** Waypoint desenhado perto do mouse (para clicar e escolher como destino). */
    private Waypoint markerAt(double mouseX, double mouseY) {
        if (!isOverworld() || !inMap(mouseX, mouseY)) return null;
        Waypoint best = null;
        double bestD = 7.0 * 7.0;
        for (Waypoint wp : WaypointStore.all()) {
            double dx = sx(wp.x + 0.5) - mouseX;
            double dy = sz(wp.z + 0.5) - mouseY;
            double d = dx * dx + dy * dy;
            if (d <= bestD) {
                bestD = d;
                best = wp;
            }
        }
        return best;
    }

    private void drawDiamond(GuiGraphics g, int cx, int cy, int r, int outline, int fill) {
        for (int i = -(r + 1); i <= r + 1; i++) {
            int w = r + 1 - Math.abs(i);
            g.fill(cx - w, cy + i, cx + w + 1, cy + i + 1, outline);
        }
        for (int i = -r; i <= r; i++) {
            int w = r - Math.abs(i);
            g.fill(cx - w, cy + i, cx + w + 1, cy + i + 1, fill);
        }
    }

    /** Marcadores no mapa; o destino selecionado ganha anel pulsante e a trilha ate ele. */
    private void drawWaypoints(GuiGraphics g, double ax, double ay, long now) {
        Waypoint sel = WaypointStore.selected();
        boolean labels = zoom >= 0.6;
        for (Waypoint wp : WaypointStore.all()) {
            double x = sx(wp.x + 0.5);
            double y = sz(wp.z + 0.5);
            boolean selected = sel != null && sel.id.equals(wp.id);
            if (selected) drawTrail(g, ax, ay, x, y, WaypointColors.rgb(wp.color), now);

            boolean inside = x >= mapX + 6 && x <= mapX + mapW - 6 && y >= mapY + 6 && y <= mapY + mapH - 6;
            if (!inside) {
                if (!selected) continue;
                x = Mth.clamp(x, mapX + 7, mapX + mapW - 7);
                y = Mth.clamp(y, mapY + 7, mapY + mapH - 7);
            }
            int rgb = 0xFF000000 | WaypointColors.rgb(wp.color);
            drawDiamond(g, (int) x, (int) y, 4, wp.global ? 0xFFE8E8E8 : 0xFF0A180B, rgb);
            if (selected) {
                double ring = 9 + 2 * Math.sin(now / 200.0);
                for (int a = 0; a < 360; a += 30) {
                    double rad = Math.toRadians(a);
                    int rx = (int) (x + Math.cos(rad) * ring);
                    int ry = (int) (y + Math.sin(rad) * ring);
                    g.fill(rx, ry, rx + 1, ry + 1, rgb);
                }
            }
            if (labels && inside) g.drawString(this.font, wp.name, (int) x + 7, (int) y - 4, rgb, true);
        }
    }

    /** Trilha tracejada animada (os pontos andam em direcao ao destino). */
    private void drawTrail(GuiGraphics g, double ax, double ay, double tx, double ty, int rgb, long now) {
        double dx = tx - ax;
        double dy = ty - ay;
        double len = Math.sqrt(dx * dx + dy * dy);
        if (len < 14) return;
        double ux = dx / len;
        double uy = dy / len;
        double step = Math.max(7.0, len / 300.0);
        double offset = (now / 45.0) % step;
        int dot = 0xFF000000 | rgb;
        for (double d = 10 + offset; d < len - 7; d += step) {
            int x = (int) (ax + ux * d);
            int y = (int) (ay + uy * d);
            if (x < mapX || x > mapX + mapW || y < mapY || y > mapY + mapH) continue;
            g.fill(x - 2, y - 2, x + 2, y + 2, 0x99000000);
            g.fill(x - 1, y - 1, x + 1, y + 1, dot);
        }
    }

    /** Caixa no canto superior esquerdo com o nome e a distancia do destino. */
    private void drawDestinationBox(GuiGraphics g, double px, double pz) {
        Waypoint wp = WaypointStore.selected();
        if (wp == null) return;
        String name = this.font.plainSubstrByWidth(wp.name, 90);
        String dist = WaypointUtil.formatDistance(Math.hypot(wp.x + 0.5 - px, wp.z + 0.5 - pz));
        int w = Math.max(this.font.width(name), this.font.width(dist)) + 18;
        int x = mapX + 5;
        int y = mapY + 5;
        int rgb = 0xFF000000 | WaypointColors.rgb(wp.color);
        g.fill(x, y, x + w, y + 24, 0xAA0A180B);
        g.fill(x, y, x + w, y + 1, 0xFF1E4A22);
        g.fill(x, y + 23, x + w, y + 24, 0xFF1E4A22);
        g.fill(x, y, x + 1, y + 24, 0xFF1E4A22);
        g.fill(x + w - 1, y, x + w, y + 24, 0xFF1E4A22);
        drawDiamond(g, x + 8, y + 12, 3, 0xFF0A180B, rgb);
        g.drawString(this.font, name, x + 16, y + 4, rgb, false);
        g.drawString(this.font, dist, x + 16, y + 14, COL_TEXT, false);
    }

    // ------------------------------------------------------------------ entrada

    @Override
    public void onClose() {
        if (closing) return;
        closing = true;
        closeStart = System.currentTimeMillis();
        GpsSounds.play(GpsSounds.BEEP, 0.9f);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (closing) return true;
        if (isBooting()) {
            skipBoot();
            return true;
        }
        if (button == 0) {
            int b = hoverButton(mouseX, mouseY);
            if (b >= 0) {
                pressButton(b);
                return true;
            }
            Waypoint hit = markerAt(mouseX, mouseY);
            if (hit != null) {
                if (hit.id.equals(WaypointStore.selectedId())) WaypointStore.clearSelection();
                else WaypointStore.select(hit.id);
                GpsSounds.play(GpsSounds.CHIME, 1.3f);
                return true;
            }
        }
        if (button == 1 && inMap(mouseX, mouseY) && isOverworld()) {
            openCreateAtMap(mouseX, mouseY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (closing || isBooting()) return true;
        if (button == 0) {
            viewX -= dragX / zoom;
            viewZ -= dragY / zoom;
            follow = false;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (closing || isBooting()) return true;
        zoom = Mth.clamp(zoom * (delta > 0 ? 1.2 : 1.0 / 1.2), MIN_ZOOM, MAX_ZOOM);
        long now = System.currentTimeMillis();
        if (now - lastZoomSound > 90) {
            lastZoomSound = now;
            GpsSounds.play(GpsSounds.TICK, delta > 0 ? 1.7f : 1.2f);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (closing) return true;
        if (keyCode == GLFW.GLFW_KEY_R && !isBooting()) {
            follow = true;
            GpsSounds.play(GpsSounds.BEEP, 1.2f);
            return true;
        }
        if (this.minecraft != null && this.minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            this.onClose();
            return true;
        }
        if (keyCode != GLFW.GLFW_KEY_ESCAPE && isBooting()) {
            skipBoot();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
