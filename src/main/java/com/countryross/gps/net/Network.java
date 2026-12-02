package com.countryross.gps.net;

import com.countryross.gps.CountryRossGps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Network {
    private static final String PROTOCOL = "2";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(CountryRossGps.MODID, "main"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private static int nextId = 0;

    private Network() {}

    public static void register() {
        CHANNEL.messageBuilder(GlobalListPacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(GlobalListPacket::encode)
                .decoder(GlobalListPacket::decode)
                .consumerMainThread(GlobalListPacket::handle)
                .add();
        CHANNEL.messageBuilder(CreateGlobalPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CreateGlobalPacket::encode)
                .decoder(CreateGlobalPacket::decode)
                .consumerMainThread(CreateGlobalPacket::handle)
                .add();
        CHANNEL.messageBuilder(DeleteGlobalPacket.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(DeleteGlobalPacket::encode)
                .decoder(DeleteGlobalPacket::decode)
                .consumerMainThread(DeleteGlobalPacket::handle)
                .add();
    }

    public static void sendTo(ServerPlayer player, Object msg) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }

    public static void sendToAll(Object msg) {
        CHANNEL.send(PacketDistributor.ALL.noArg(), msg);
    }

    public static void sendToServer(Object msg) {
        CHANNEL.sendToServer(msg);
    }
}
