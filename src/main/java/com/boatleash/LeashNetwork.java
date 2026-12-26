package com.boatleash;

import com.boatleash.client.ClientLeashState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

public final class LeashNetwork {

    private static final String PROTOCOL = "1";
    private static SimpleChannel channel;

    private LeashNetwork() {
    }

    public static void init() {
        channel = NetworkRegistry.newSimpleChannel(
                new ResourceLocation(BoatLeashMod.MODID, "main"),
                () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
        channel.registerMessage(0, SyncLeashPacket.class,
                SyncLeashPacket::encode, SyncLeashPacket::decode, SyncLeashPacket::handle);
    }

    public static void sendToTracking(Entity entity, SyncLeashPacket packet) {
        channel.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), packet);
    }

    public static void sendToPlayer(ServerPlayer player, SyncLeashPacket packet) {
        channel.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public record SyncLeashPacket(int boatId, int holderId) {

        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(boatId);
            buf.writeVarInt(holderId);
        }

        public static SyncLeashPacket decode(FriendlyByteBuf buf) {
            return new SyncLeashPacket(buf.readVarInt(), buf.readVarInt());
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            context.get().enqueueWork(() -> ClientLeashState.update(boatId, holderId));
            context.get().setPacketHandled(true);
        }
    }
}
