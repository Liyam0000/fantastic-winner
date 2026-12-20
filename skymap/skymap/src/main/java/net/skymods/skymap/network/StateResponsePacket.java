package net.skymods.skymap.network;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Serveur -> client : JSON de l'état en direct. */
public class StateResponsePacket {
    public final byte[] json;

    public StateResponsePacket(byte[] json) { this.json = json; }

    public static void encode(StateResponsePacket p, FriendlyByteBuf buf) { buf.writeByteArray(p.json); }

    public static StateResponsePacket decode(FriendlyByteBuf buf) { return new StateResponsePacket(buf.readByteArray()); }

    public static void handle(StateResponsePacket p, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> net.skymods.skymap.client.ClientHooks.onState(p.json)));
        c.setPacketHandled(true);
    }
}
