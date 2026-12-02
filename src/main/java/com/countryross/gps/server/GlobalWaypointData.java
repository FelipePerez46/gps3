package com.countryross.gps.server;

import com.countryross.gps.waypoint.Waypoint;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;

/** Waypoints globais, guardados no mundo do servidor. */
public class GlobalWaypointData extends SavedData {
    public final List<Waypoint> list = new ArrayList<>();

    public static GlobalWaypointData load(CompoundTag tag) {
        GlobalWaypointData d = new GlobalWaypointData();
        ListTag l = tag.getList("waypoints", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag t = l.getCompound(i);
            if (!t.hasUUID("id") || !t.hasUUID("owner")) continue;
            d.list.add(new Waypoint(t.getUUID("id"), t.getString("name"), t.getInt("color"),
                    t.getInt("x"), t.getInt("y"), t.getInt("z"), true, t.getUUID("owner"), t.getString("ownerName")));
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag l = new ListTag();
        for (Waypoint w : list) {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", w.id);
            t.putString("name", w.name);
            t.putInt("color", w.color);
            t.putInt("x", w.x);
            t.putInt("y", w.y);
            t.putInt("z", w.z);
            t.putUUID("owner", w.owner);
            t.putString("ownerName", w.ownerName);
            l.add(t);
        }
        tag.put("waypoints", l);
        return tag;
    }

    public static GlobalWaypointData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(GlobalWaypointData::load, GlobalWaypointData::new, "countryross_gps_waypoints");
    }
}
