package com.countryross.gps.client.waypoint;

import com.countryross.gps.GpsConfig;
import com.countryross.gps.waypoint.Waypoint;
import com.countryross.gps.waypoint.WaypointColors;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Waypoints no cliente: os pessoais (salvos no computador do jogador, por mundo/servidor), os globais
 * (recebidos do servidor) e o destino selecionado.
 */
public final class WaypointStore {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAGIC = 0x47505733;
    private static final UUID NOBODY = new UUID(0L, 0L);

    private static final List<Waypoint> personal = new ArrayList<>();
    private static List<Waypoint> globals = new ArrayList<>();
    private static List<Waypoint> cache;
    private static UUID selected;
    private static Path file;
    private static int version = 0;

    private WaypointStore() {}

    // ------------------------------------------------------------------ consulta

    /** Muda toda vez que a lista ou a selecao mudam (para as telas se atualizarem). */
    public static int version() {
        return version;
    }

    public static List<Waypoint> all() {
        if (cache == null) {
            List<Waypoint> out = new ArrayList<>(globals.size() + personal.size());
            out.addAll(globals);
            out.addAll(personal);
            cache = Collections.unmodifiableList(out);
        }
        return cache;
    }

    public static Waypoint find(UUID id) {
        if (id == null) return null;
        for (Waypoint w : all()) if (w.id.equals(id)) return w;
        return null;
    }

    public static UUID selectedId() {
        return selected;
    }

    /** O destino atual, ou null. */
    public static Waypoint selected() {
        return find(selected);
    }

    public static int personalCount() {
        return personal.size();
    }

    // ------------------------------------------------------------------ alteracoes

    private static void changed() {
        cache = null;
        version++;
    }

    public static void select(UUID id) {
        selected = id;
        changed();
        save();
    }

    public static void clearSelection() {
        if (selected == null) return;
        selected = null;
        changed();
        save();
    }

    /** @return false se atingiu o limite de waypoints pessoais. */
    public static boolean addPersonal(String name, int color, int x, int y, int z) {
        if (personal.size() >= GpsConfig.maxPersonalWaypoints()) return false;
        Minecraft mc = Minecraft.getInstance();
        UUID owner = mc.player != null ? mc.player.getUUID() : NOBODY;
        personal.add(new Waypoint(UUID.randomUUID(), name, WaypointColors.clamp(color), x, y, z, false, owner, ""));
        changed();
        save();
        return true;
    }

    public static void removePersonal(UUID id) {
        if (personal.removeIf(w -> w.id.equals(id))) {
            if (id.equals(selected)) selected = null;
            changed();
            save();
        }
    }

    /** Chamado quando o servidor envia a lista de waypoints globais. */
    public static void setGlobals(List<Waypoint> list) {
        globals = new ArrayList<>(list);
        cache = null;
        if (selected != null && find(selected) == null) selected = null;
        changed();
        save();
    }

    // ------------------------------------------------------------------ salvar / carregar (pessoais)

    public static void clear() {
        personal.clear();
        globals = new ArrayList<>();
        selected = null;
        file = null;
        changed();
    }

    public static void load(Path f) {
        clear();
        file = f;
        if (!Files.exists(f)) return;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(f)))) {
            if (in.readInt() != MAGIC) return;
            if (in.readBoolean()) selected = new UUID(in.readLong(), in.readLong());
            int n = in.readInt();
            for (int i = 0; i < n; i++) {
                UUID id = new UUID(in.readLong(), in.readLong());
                String name = in.readUTF();
                int color = in.readInt();
                int x = in.readInt();
                int y = in.readInt();
                int z = in.readInt();
                personal.add(new Waypoint(id, name, color, x, y, z, false, NOBODY, ""));
            }
        } catch (Exception e) {
            LOGGER.error("[GPS] Nao consegui carregar os waypoints {}: {}", f, e.toString());
            personal.clear();
            selected = null;
        }
        changed();
    }

    private static void save() {
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
                out.writeInt(MAGIC);
                out.writeBoolean(selected != null);
                if (selected != null) {
                    out.writeLong(selected.getMostSignificantBits());
                    out.writeLong(selected.getLeastSignificantBits());
                }
                out.writeInt(personal.size());
                for (Waypoint w : personal) {
                    out.writeLong(w.id.getMostSignificantBits());
                    out.writeLong(w.id.getLeastSignificantBits());
                    out.writeUTF(w.name);
                    out.writeInt(w.color);
                    out.writeInt(w.x);
                    out.writeInt(w.y);
                    out.writeInt(w.z);
                }
            }
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOGGER.error("[GPS] Nao consegui salvar os waypoints: {}", e.toString());
        }
    }
}
