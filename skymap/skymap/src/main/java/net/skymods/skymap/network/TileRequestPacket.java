package net.skymods.skymap.network;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.skymods.skymap.MapRuntime;

/** Client -> serveur : demande une tuile de la carte. */
public class TileRequestPacket {
    public final String dim;
    public final int n, tx, tz;

    public TileRequestPacket(String dim, int n, int tx, int tz) {
        this.dim = dim; this.n = n; this.tx = tx; this.tz = tz;
    }

    public static void encode(TileRequestPacket p, FriendlyByteBuf buf) {
        buf.writeUtf(p.dim, 64);
        buf.writeVarInt(p.n);
        buf.writeInt(p.tx);
        buf.writeInt(p.tz);
    }

    public static TileRequestPacket decode(FriendlyByteBuf buf) {
        return new TileRequestPacket(buf.readUtf(64), buf.readVarInt(), buf.readInt(), buf.readInt());
    }

    public static void handle(TileRequestPacket p, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.setPacketHandled(true);
        ServerPlayer sp = c.getSender();
        if (sp != null) MapRuntime.serveTile(sp, p.dim, p.n, p.tx, p.tz);
    }
}
