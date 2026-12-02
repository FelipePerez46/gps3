package com.countryross.gps.client.waypoint;

import com.countryross.gps.GpsConfig;
import com.countryross.gps.client.map.MapTracker;
import com.countryross.gps.waypoint.Waypoint;
import com.countryross.gps.waypoint.WaypointColors;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import org.joml.Vector3f;

/** Marcador do destino selecionado, desenhado na tela do jogo (fora do GPS). */
public final class WaypointHud {
    /** Campo de visao vertical atual, atualizado pelo evento ComputeFov. */
    public static double fov = 70.0;

    private WaypointHud() {}

    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        if (p == null || level == null || mc.options.hideGui) return;
        if (!GpsConfig.showWaypointHud()) return;
        if (level.dimension() != Level.OVERWORLD) return;
        if (GpsConfig.requireItem() && !MapTracker.hasGps(p)) return;
        Waypoint wp = WaypointStore.selected();
        if (wp == null) return;

        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 cp = cam.getPosition();
        double tx = wp.x + 0.5;
        double ty = wp.y + 1.5;
        double tz = wp.z + 0.5;
        double dx = tx - cp.x;
        double dy = ty - cp.y;
        double dz = tz - cp.z;

        Vector3f look = cam.getLookVector();
        Vector3f left = cam.getLeftVector();
        Vector3f up = cam.getUpVector();
        double fwd = dx * look.x() + dy * look.y() + dz * look.z();
        double lf = dx * left.x() + dy * left.y() + dz * left.z();
        double upv = dx * up.x() + dy * up.y() + dz * up.z();

        double tanHalf = Math.tan(Math.toRadians(fov) / 2.0);
        double aspect = (double) w / (double) h;

        boolean onScreen = false;
        double px = w / 2.0;
        double py = h / 2.0;
        if (fwd > 0.1) {
            double nx = -lf / (fwd * tanHalf * aspect);
            double ny = upv / (fwd * tanHalf);
            if (Math.abs(nx) < 0.92 && Math.abs(ny) < 0.88) {
                onScreen = true;
                px = w / 2.0 + nx * (w / 2.0);
                py = h / 2.0 - ny * (h / 2.0);
            }
        }
        if (!onScreen) {
            double vx = -lf;
            double vy = -upv;
            if (Math.abs(vx) < 1e-6 && Math.abs(vy) < 1e-6) vy = 1.0;
            double mx = w / 2.0 - 18;
            double my = h / 2.0 - 22;
            double s = Math.min(mx / Math.max(1e-6, Math.abs(vx)), my / Math.max(1e-6, Math.abs(vy)));
            px = w / 2.0 + vx * s;
            py = h / 2.0 + vy * s;
        }

        double dist = Math.hypot(wp.x + 0.5 - p.getX(), wp.z + 0.5 - p.getZ());
        int rgb = 0xFF000000 | WaypointColors.rgb(wp.color);
        int x = (int) px;
        int y = (int) py;
        double pulse = 0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 350.0);

        if (onScreen) {
            drawDiamond(g, x, y, 5, 0xFF000000, rgb);
            int ring = 8 + (int) (pulse * 2);
            for (int a = 0; a < 360; a += 30) {
                double rad = Math.toRadians(a);
                int rx = x + (int) (Math.cos(rad) * ring);
                int ry = y + (int) (Math.sin(rad) * ring);
                g.fill(rx, ry, rx + 1, ry + 1, 0x99000000 | WaypointColors.rgb(wp.color));
            }
            g.drawCenteredString(mc.font, wp.name, x, y - 22, rgb);
            g.drawCenteredString(mc.font, WaypointUtil.formatDistance(dist), x, y + 11, 0xFFFFFFFF);
        } else {
            drawDiamond(g, x, y, 4, 0xFF000000, rgb);
            g.drawCenteredString(mc.font, WaypointUtil.formatDistance(dist), x, y + 8, 0xFFFFFFFF);
        }
    }

    private static void drawDiamond(GuiGraphics g, int cx, int cy, int r, int outline, int fill) {
        for (int i = -(r + 1); i <= r + 1; i++) {
            int w = r + 1 - Math.abs(i);
            g.fill(cx - w, cy + i, cx + w + 1, cy + i + 1, outline);
        }
        for (int i = -r; i <= r; i++) {
            int w = r - Math.abs(i);
            g.fill(cx - w, cy + i, cx + w + 1, cy + i + 1, fill);
        }
    }
}
