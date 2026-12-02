package com.countryross.gps.client.waypoint;

import com.countryross.gps.client.GpsSounds;
import com.countryross.gps.net.DeleteGlobalPacket;
import com.countryross.gps.net.Network;
import com.countryross.gps.waypoint.Waypoint;
import com.countryross.gps.waypoint.WaypointColors;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Lista de waypoints: escolher o destino ou apagar. */
public class WaypointListScreen extends Screen {
    private static final int PANEL_W = 264;
    private static final int PANEL_H = 190;
    private static final int ROWS = 7;
    private static final int ROW_H = 18;
    private static final int COL_OUTER = 0xFF1C1F18;
    private static final int COL_BODY = 0xFF2E3328;
    private static final int COL_TEXT = 0xFF9BD17A;
    private static final int COL_DIM = 0xFF5F8A4A;

    private final Screen parent;
    private List<Waypoint> rows = new ArrayList<>();
    private int page = 0;
    private int seenVersion = -1;
    private UUID highlighted;
    private Button navButton, delButton, prevButton, nextButton;
    private int panelX, panelY;

    public WaypointListScreen(Screen parent) {
        super(Component.translatable("gui.countryross_gps.wp.list.title"));
        this.parent = parent;
    }

    private double distanceTo(LocalPlayer p, Waypoint w) {
        return Math.hypot(w.x + 0.5 - p.getX(), w.z + 0.5 - p.getZ());
    }

    private void refreshRows() {
        List<Waypoint> list = new ArrayList<>(WaypointStore.all());
        LocalPlayer p = this.minecraft != null ? this.minecraft.player : null;
        if (p != null) list.sort(Comparator.comparingDouble((Waypoint w) -> distanceTo(p, w)));
        rows = list;
        int maxPage = Math.max(0, (rows.size() - 1) / ROWS);
        page = Mth.clamp(page, 0, maxPage);
        if (highlighted != null && WaypointStore.find(highlighted) == null) highlighted = null;
        seenVersion = WaypointStore.version();
        updateButtons();
    }

    private boolean canDelete(Waypoint w) {
        if (!w.global) return true;
        LocalPlayer p = this.minecraft != null ? this.minecraft.player : null;
        return p != null && (w.owner.equals(p.getUUID()) || p.hasPermissions(2));
    }

    private void updateButtons() {
        if (navButton == null) return;
        Waypoint w = WaypointStore.find(highlighted);
        navButton.active = w != null;
        navButton.setMessage(Component.translatable(
                highlighted != null && highlighted.equals(WaypointStore.selectedId())
                        ? "gui.countryross_gps.wp.stop" : "gui.countryross_gps.wp.navigate"));
        delButton.active = w != null && canDelete(w);
        prevButton.active = page > 0;
        nextButton.active = (page + 1) * ROWS < rows.size();
    }

    @Override
    protected void init() {
        panelX = (this.width - PANEL_W) / 2;
        panelY = (this.height - PANEL_H) / 2;

        navButton = this.addRenderableWidget(Button.builder(Component.empty(), b -> navigate())
                .bounds(panelX + 12, panelY + 160, 76, 20).build());
        delButton = this.addRenderableWidget(Button.builder(Component.translatable("gui.countryross_gps.wp.delete"),
                b -> delete()).bounds(panelX + 94, panelY + 160, 76, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("gui.countryross_gps.wp.close"),
                b -> onClose()).bounds(panelX + 176, panelY + 160, 76, 20).build());
        prevButton = this.addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            page--;
            updateButtons();
        }).bounds(panelX + PANEL_W - 52, panelY + 6, 20, 14).build());
        nextButton = this.addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            page++;
            updateButtons();
        }).bounds(panelX + PANEL_W - 28, panelY + 6, 20, 14).build());
        refreshRows();
    }

    private void navigate() {
        if (highlighted == null) return;
        if (highlighted.equals(WaypointStore.selectedId())) WaypointStore.clearSelection();
        else WaypointStore.select(highlighted);
        GpsSounds.play(GpsSounds.CHIME, 1.3f);
        updateButtons();
    }

    private void delete() {
        Waypoint w = WaypointStore.find(highlighted);
        if (w == null || !canDelete(w)) return;
        if (w.global) Network.sendToServer(new DeleteGlobalPacket(w.id));
        else WaypointStore.removePersonal(w.id);
        GpsSounds.play(GpsSounds.BEEP, 0.6f);
        highlighted = null;
        refreshRows();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (seenVersion != WaypointStore.version()) refreshRows();
        this.renderBackground(g);
        g.fill(panelX - 2, panelY - 2, panelX + PANEL_W + 2, panelY + PANEL_H + 2, COL_OUTER);
        g.fill(panelX, panelY, panelX + PANEL_W, panelY + PANEL_H, COL_BODY);

        g.drawString(this.font, this.title, panelX + 12, panelY + 10, COL_TEXT, false);
        int pages = Math.max(1, (rows.size() + ROWS - 1) / ROWS);
        String pageText = (page + 1) + "/" + pages;
        g.drawString(this.font, pageText, panelX + PANEL_W - 56 - this.font.width(pageText), panelY + 10, COL_DIM,
                false);

        LocalPlayer p = this.minecraft != null ? this.minecraft.player : null;
        if (rows.isEmpty()) {
            g.drawCenteredString(this.font, Component.translatable("gui.countryross_gps.wp.list.empty"),
                    panelX + PANEL_W / 2, panelY + 80, COL_DIM);
        }
        UUID dest = WaypointStore.selectedId();
        for (int i = 0; i < ROWS; i++) {
            int idx = page * ROWS + i;
            if (idx >= rows.size()) break;
            Waypoint w = rows.get(idx);
            int ry = panelY + 26 + i * ROW_H;
            boolean hl = w.id.equals(highlighted);
            boolean hover = mouseX >= panelX + 8 && mouseX < panelX + PANEL_W - 8 && mouseY >= ry
                    && mouseY < ry + ROW_H - 2;
            if (hl) g.fill(panelX + 8, ry, panelX + PANEL_W - 8, ry + ROW_H - 2, 0x663FA83F);
            else if (hover) g.fill(panelX + 8, ry, panelX + PANEL_W - 8, ry + ROW_H - 2, 0x333FA83F);

            if (w.id.equals(dest)) g.drawString(this.font, ">", panelX + 11, ry + 5, COL_TEXT, false);
            g.fill(panelX + 22, ry + 3, panelX + 32, ry + 13, 0xFF000000 | WaypointColors.rgb(w.color));

            String dist = p != null ? WaypointUtil.formatDistance(distanceTo(p, w)) : "";
            int distX = panelX + PANEL_W - 12 - this.font.width(dist);
            g.drawString(this.font, dist, distX, ry + 5, COL_TEXT, false);
            String tag = w.global ? "[G]" : "[P]";
            int tagX = distX - 6 - this.font.width(tag);
            g.drawString(this.font, tag, tagX, ry + 5, w.global ? 0xFFE8E8E8 : COL_DIM, false);
            String name = this.font.plainSubstrByWidth(w.name, Math.max(20, tagX - (panelX + 38) - 6));
            g.drawString(this.font, name, panelX + 38, ry + 5, 0xFF000000 | WaypointColors.rgb(w.color), false);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= panelX + 8 && mouseX < panelX + PANEL_W - 8) {
            for (int i = 0; i < ROWS; i++) {
                int idx = page * ROWS + i;
                if (idx >= rows.size()) break;
                int ry = panelY + 26 + i * ROW_H;
                if (mouseY >= ry && mouseY < ry + ROW_H - 2) {
                    highlighted = rows.get(idx).id;
                    GpsSounds.play(GpsSounds.TICK, 1.4f);
                    updateButtons();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) this.minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
