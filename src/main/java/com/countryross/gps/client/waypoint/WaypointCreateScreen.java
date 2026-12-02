package com.countryross.gps.client.waypoint;

import com.countryross.gps.GpsConfig;
import com.countryross.gps.client.GpsSounds;
import com.countryross.gps.net.CreateGlobalPacket;
import com.countryross.gps.net.Network;
import com.countryross.gps.waypoint.Waypoint;
import com.countryross.gps.waypoint.WaypointColors;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Janela para criar um waypoint: nome, cor e se e pessoal ou global. */
public class WaypointCreateScreen extends Screen {
    private static final int PANEL_W = 230;
    private static final int PANEL_H = 154;
    private static final int COL_OUTER = 0xFF1C1F18;
    private static final int COL_BODY = 0xFF2E3328;
    private static final int COL_TEXT = 0xFF9BD17A;
    private static final int COL_DIM = 0xFF5F8A4A;
    private static final int COL_WARN = 0xFFD0603C;

    private final Screen parent;
    private final int wx, wy, wz;
    private EditBox nameBox;
    private int color = WaypointColors.DEFAULT;
    private boolean global = false;
    private Component error;
    private int panelX, panelY;

    public WaypointCreateScreen(Screen parent, int x, int y, int z) {
        super(Component.translatable("gui.countryross_gps.wp.title"));
        this.parent = parent;
        this.wx = x;
        this.wy = y;
        this.wz = z;
    }

    private Component scopeLabel() {
        return Component.translatable(global ? "gui.countryross_gps.wp.scope.global"
                : "gui.countryross_gps.wp.scope.personal");
    }

    @Override
    protected void init() {
        panelX = (this.width - PANEL_W) / 2;
        panelY = (this.height - PANEL_H) / 2;

        String old = nameBox != null ? nameBox.getValue() : "";
        nameBox = new EditBox(this.font, panelX + 12, panelY + 32, PANEL_W - 24, 16,
                Component.translatable("gui.countryross_gps.wp.name"));
        nameBox.setMaxLength(Waypoint.MAX_NAME);
        nameBox.setValue(old);
        this.addRenderableWidget(nameBox);
        this.setInitialFocus(nameBox);

        this.addRenderableWidget(Button.builder(scopeLabel(), b -> {
            global = !global;
            error = null;
            b.setMessage(scopeLabel());
        }).bounds(panelX + 12, panelY + 98, PANEL_W - 24, 18).build());

        this.addRenderableWidget(Button.builder(Component.translatable("gui.countryross_gps.wp.create"),
                b -> create()).bounds(panelX + 12, panelY + 124, 100, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("gui.countryross_gps.wp.cancel"),
                b -> onClose()).bounds(panelX + PANEL_W - 112, panelY + 124, 100, 20).build());
    }

    private void create() {
        if (this.minecraft == null) return;
        String name = Waypoint.cleanName(nameBox.getValue());
        if (name.isEmpty()) {
            name = Component.translatable("gui.countryross_gps.wp.default_name",
                    WaypointStore.personalCount() + 1).getString();
        }
        if (global) {
            if (GpsConfig.globalWaypointsOpOnly() && this.minecraft.player != null
                    && !this.minecraft.player.hasPermissions(2)) {
                error = Component.translatable("message.countryross_gps.global_denied");
                return;
            }
            Network.sendToServer(new CreateGlobalPacket(name, color, wx, wy, wz));
        } else if (!WaypointStore.addPersonal(name, color, wx, wy, wz)) {
            error = Component.translatable("message.countryross_gps.personal_limit");
            return;
        }
        GpsSounds.play(GpsSounds.CHIME, 1.2f);
        this.minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        g.fill(panelX - 2, panelY - 2, panelX + PANEL_W + 2, panelY + PANEL_H + 2, COL_OUTER);
        g.fill(panelX, panelY, panelX + PANEL_W, panelY + PANEL_H, COL_BODY);

        g.drawString(this.font, this.title, panelX + 12, panelY + 10, COL_TEXT, false);
        g.drawString(this.font, Component.translatable("gui.countryross_gps.wp.name"), panelX + 12, panelY + 22,
                COL_DIM, false);
        g.drawString(this.font, Component.translatable("gui.countryross_gps.wp.color"), panelX + 12, panelY + 54,
                COL_DIM, false);

        for (int i = 0; i < WaypointColors.RGB.length; i++) {
            int sx = panelX + 12 + i * 26;
            int sy = panelY + 64;
            g.fill(sx - 1, sy - 1, sx + 21, sy + 17, i == color ? 0xFFFFFFFF : COL_OUTER);
            g.fill(sx, sy, sx + 20, sy + 16, 0xFF000000 | WaypointColors.rgb(i));
        }

        if (error != null) {
            g.drawString(this.font, error, panelX + 12, panelY + 86, COL_WARN, false);
        } else {
            g.drawString(this.font, Component.translatable("gui.countryross_gps.wp.position", wx, wy, wz),
                    panelX + 12, panelY + 86, COL_DIM, false);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int i = 0; i < WaypointColors.RGB.length; i++) {
                int sx = panelX + 12 + i * 26;
                int sy = panelY + 64;
                if (mouseX >= sx && mouseX < sx + 20 && mouseY >= sy && mouseY < sy + 16) {
                    color = i;
                    GpsSounds.play(GpsSounds.TICK, 1.5f);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            create();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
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
