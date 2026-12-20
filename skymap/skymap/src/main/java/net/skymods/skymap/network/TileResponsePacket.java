package net.skymods.skymap.network;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Serveur -> client : PNG de la tuile (tableau vide = rien de rendu). */
public class TileResponsePacket {
    public final String dim;
    public final int n, tx, tz;
    public final byte[] png;

    public TileResponsePacket(String dim, int n, int tx, int tz, byte[] png) {
        this.dim = dim; this.n = n; this.tx = tx; this.tz = tz; this.png = png;
    }

    public static void encode(TileResponsePacket p, FriendlyByteBuf buf) {
        buf.writeUtf(p.dim, 64);
        buf.writeVarInt(p.n);
        buf.writeInt(p.tx);
        buf.writeInt(p.tz);
        buf.writeByteArray(p.png);
    }

    public static TileResponsePacket decode(FriendlyByteBuf buf) {
        return new TileResponsePacket(buf.readUtf(64), buf.readVarInt(), buf.readInt(), buf.readInt(), buf.readByteArray());
    }

    public static void handle(TileResponsePacket p, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> net.skymods.skymap.client.ClientHooks.onTile(p.dim, p.n, p.tx, p.tz, p.png)));
        c.setPacketHandled(true);
    }
}
