package com.countryross.gps.server;

import com.countryross.gps.net.GlobalListPacket;
import com.countryross.gps.net.Network;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;

public class ServerEvents {
    /** Ao entrar, o jogador recebe a lista de waypoints globais. */
    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MinecraftServer server = player.getServer();
            if (server == null) return;
            Network.sendTo(player, new GlobalListPacket(new ArrayList<>(GlobalWaypointData.get(server).list)));
        }
    }
}
