package com.countryross.gps.net;

import com.countryross.gps.client.waypoint.WaypointStore;
import com.countryross.gps.waypoint.Waypoint;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Servidor -> cliente: lista completa de waypoints globais. */
public class GlobalListPacket {
    public final List<Waypoint> list;

    public GlobalListPacket(List<Waypoint> list) {
        this.list = list;
    }

    public static void encode(GlobalListPacket p, FriendlyByteBuf b) {
        b.writeVarInt(p.list.size());
        for (Waypoint w : p.list) w.write(b);
    }

    public static GlobalListPacket decode(FriendlyByteBuf b) {
        int n = Math.min(b.readVarInt(), 2000);
        List<Waypoint> list = new ArrayList<>();
        for (int i = 0; i < n; i++) list.add(Waypoint.read(b));
        return new GlobalListPacket(list);
    }

    public static void handle(GlobalListPacket p, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> WaypointStore.setGlobals(p.list));
    }
}
