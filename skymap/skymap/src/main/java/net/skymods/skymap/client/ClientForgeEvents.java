package net.skymods.skymap.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.skymods.skymap.SkyMap;
import net.skymods.skymap.network.MapNetwork;

@Mod.EventBusSubscriber(modid = SkyMap.MODID, value = Dist.CLIENT)
public final class ClientForgeEvents {
    private ClientForgeEvents() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        while (ClientModEvents.OPEN_KEY.consumeClick()) {
            if (mc.player == null || mc.level == null || mc.screen != null || mc.getConnection() == null) continue;
            if (!MapNetwork.CHANNEL.isRemotePresent(mc.getConnection().getConnection())) {
                mc.player.displayClientMessage(Component.translatable("skymap.no_server"), true);
                continue;
            }
            mc.setScreen(new MapScreen());
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        TileCache.clear();
        ClientHooks.state = new com.google.gson.JsonObject();
        ClientHooks.stateTime = 0;
    }
}
