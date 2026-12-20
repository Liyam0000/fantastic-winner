package net.skymods.skymap.network;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import net.skymods.skymap.SkyMap;

/** Canal réseau optionnel : un client sans le mod (ou un serveur sans le mod) reste compatible. */
public final class MapNetwork {
    private MapNetwork() {}

    private static final String PROTOCOL = "1";

    private static boolean ok(String s) {
        return PROTOCOL.equals(s) || NetworkRegistry.ABSENT.equals(s);
    }

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(SkyMap.MODID, "main"),
            () -> PROTOCOL, MapNetwork::ok, MapNetwork::ok);

    public static void register() {
        CHANNEL.registerMessage(0, TileRequestPacket.class,
                TileRequestPacket::encode, TileRequestPacket::decode, TileRequestPacket::handle);
        CHANNEL.registerMessage(1, TileResponsePacket.class,
                TileResponsePacket::encode, TileResponsePacket::decode, TileResponsePacket::handle);
        CHANNEL.registerMessage(2, StateRequestPacket.class,
                StateRequestPacket::encode, StateRequestPacket::decode, StateRequestPacket::handle);
        CHANNEL.registerMessage(3, StateResponsePacket.class,
                StateResponsePacket::encode, StateResponsePacket::decode, StateResponsePacket::handle);
    }
}
