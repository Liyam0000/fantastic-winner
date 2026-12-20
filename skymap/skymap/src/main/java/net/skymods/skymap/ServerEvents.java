package net.skymods.skymap;

import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = SkyMap.MODID)
public final class ServerEvents {
    private ServerEvents() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent e) {
        MapRuntime.start(e.getServer());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent e) {
        MapRuntime.stop();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !MapRuntime.running()) return;
        MapRuntime.tick(e.getServer());
    }

    /** Dernier rendu d'un chunk juste avant qu'il se décharge : c'est ce qui remplit la carte au fil de l'exploration. */
    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload e) {
        if (e.getChunk() instanceof LevelChunk lc) MapRuntime.renderChunk(e.getLevel(), lc);
    }
}
