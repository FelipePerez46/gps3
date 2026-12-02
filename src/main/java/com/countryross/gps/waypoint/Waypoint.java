package com.countryross.gps.waypoint;

import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/** Um marcador no mapa. Pessoal (so o dono ve) ou global (todos veem, guardado no servidor). */
public final class Waypoint {
    public static final int MAX_NAME = 24;

    public final UUID id;
    public final String name;
    public final int color;
    public final int x, y, z;
    public final boolean global;
    public final UUID owner;
    public final String ownerName;

    public Waypoint(UUID id, String name, int color, int x, int y, int z, boolean global, UUID owner,
                    String ownerName) {
        this.id = id;
        this.name = name;
        this.color = WaypointColors.clamp(color);
        this.x = x;
        this.y = y;
        this.z = z;
        this.global = global;
        this.owner = owner;
        this.ownerName = ownerName == null ? "" : ownerName;
    }

    /** Remove caracteres de controle e codigos de cor, apara e limita o tamanho. */
    public static String cleanName(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : raw.toCharArray()) {
            if (c >= 32 && c != 127 && c != '\u00a7') sb.append(c);
        }
        String s = sb.toString().trim();
        return s.length() > MAX_NAME ? s.substring(0, MAX_NAME).trim() : s;
    }

    public void write(FriendlyByteBuf b) {
        b.writeUUID(id);
        b.writeUtf(name, 64);
        b.writeVarInt(color);
        b.writeInt(x);
        b.writeInt(y);
        b.writeInt(z);
        b.writeBoolean(global);
        b.writeUUID(owner);
        b.writeUtf(ownerName, 64);
    }

    public static Waypoint read(FriendlyByteBuf b) {
        UUID id = b.readUUID();
        String name = b.readUtf(64);
        int color = b.readVarInt();
        int x = b.readInt();
        int y = b.readInt();
        int z = b.readInt();
        boolean global = b.readBoolean();
        UUID owner = b.readUUID();
        String ownerName = b.readUtf(64);
        return new Waypoint(id, name, color, x, y, z, global, owner, ownerName);
    }
}
