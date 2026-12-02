package com.countryross.gps.net;

import com.countryross.gps.GpsConfig;
import com.countryross.gps.server.GlobalWaypointData;
import com.countryross.gps.waypoint.Waypoint;
import com.countryross.gps.waypoint.WaypointColors;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.UUID;
import java.util.function.Supplier;

/** Cliente -> servidor: pedido para criar um waypoint global. O servidor valida tudo. */
public class CreateGlobalPacket {
    public final String name;
    public final int color, x, y, z;

    public CreateGlobalPacket(String name, int color, int x, int y, int z) {
        this.name = name;
        this.color = color;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public static void encode(CreateGlobalPacket p, FriendlyByteBuf b) {
        b.writeUtf(p.name, 64);
        b.writeVarInt(p.color);
        b.writeInt(p.x);
        b.writeInt(p.y);
        b.writeInt(p.z);
    }

    public static CreateGlobalPacket decode(FriendlyByteBuf b) {
        return new CreateGlobalPacket(b.readUtf(64), b.readVarInt(), b.readInt(), b.readInt(), b.readInt());
    }

    public static void handle(CreateGlobalPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender == null) return;
        MinecraftServer server = sender.getServer();
        if (server == null) return;

        boolean op = sender.hasPermissions(2);
        if (GpsConfig.globalWaypointsOpOnly() && !op) {
            sender.sendSystemMessage(Component.translatable("message.countryross_gps.global_denied"));
            return;
        }
        String name = Waypoint.cleanName(p.name);
        if (name.isEmpty()) return;
        if (Math.abs(p.x) > 30_000_000 || Math.abs(p.z) > 30_000_000 || p.y < -2048 || p.y > 4096) return;

        GlobalWaypointData data = GlobalWaypointData.get(server);
        if (data.list.size() >= GpsConfig.maxGlobalWaypoints()) {
            sender.sendSystemMessage(Component.translatable("message.countryross_gps.global_limit"));
            return;
        }
        int mine = 0;
        for (Waypoint w : data.list) if (w.owner.equals(sender.getUUID())) mine++;
        if (mine >= GpsConfig.maxGlobalPerPlayer() && !op) {
            sender.sendSystemMessage(Component.translatable("message.countryross_gps.global_player_limit"));
            return;
        }

        data.list.add(new Waypoint(UUID.randomUUID(), name, WaypointColors.clamp(p.color), p.x, p.y, p.z, true,
                sender.getUUID(), sender.getGameProfile().getName()));
        data.setDirty();
        Network.sendToAll(new GlobalListPacket(new ArrayList<>(data.list)));
    }
}
