package com.countryross.gps.net;

import com.countryross.gps.server.GlobalWaypointData;
import com.countryross.gps.waypoint.Waypoint;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.UUID;
import java.util.function.Supplier;

/** Cliente -> servidor: pedido para apagar um waypoint global (so o dono ou um OP). */
public class DeleteGlobalPacket {
    public final UUID id;

    public DeleteGlobalPacket(UUID id) {
        this.id = id;
    }

    public static void encode(DeleteGlobalPacket p, FriendlyByteBuf b) {
        b.writeUUID(p.id);
    }

    public static DeleteGlobalPacket decode(FriendlyByteBuf b) {
        return new DeleteGlobalPacket(b.readUUID());
    }

    public static void handle(DeleteGlobalPacket p, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender == null) return;
        MinecraftServer server = sender.getServer();
        if (server == null) return;

        GlobalWaypointData data = GlobalWaypointData.get(server);
        Waypoint target = null;
        for (Waypoint w : data.list) if (w.id.equals(p.id)) target = w;
        if (target == null) return;
        if (!target.owner.equals(sender.getUUID()) && !sender.hasPermissions(2)) {
            sender.sendSystemMessage(Component.translatable("message.countryross_gps.global_delete_denied"));
            return;
        }
        data.list.remove(target);
        data.setDirty();
        Network.sendToAll(new GlobalListPacket(new ArrayList<>(data.list)));
    }
}
