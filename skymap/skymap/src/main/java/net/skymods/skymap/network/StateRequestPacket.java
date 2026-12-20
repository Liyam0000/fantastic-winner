package net.skymods.skymap.network;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.skymods.skymap.MapRuntime;

/** Client -> serveur : demande l'état en direct (joueurs, avions, pistes, transports). */
public class StateRequestPacket {
    public static void encode(StateRequestPacket p, FriendlyByteBuf buf) {}

    public static StateRequestPacket decode(FriendlyByteBuf buf) { return new StateRequestPacket(); }

    public static void handle(StateRequestPacket p, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.setPacketHandled(true);
        ServerPlayer sp = c.getSender();
        if (sp == null || !MapRuntime.running()) return;
        MapNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> sp),
                new StateResponsePacket(MapRuntime.stateJson.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
}
