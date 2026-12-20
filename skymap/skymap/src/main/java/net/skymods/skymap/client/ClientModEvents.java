package net.skymods.skymap.client;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.skymods.skymap.SkyMap;

@Mod.EventBusSubscriber(modid = SkyMap.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientModEvents {
    private ClientModEvents() {}

    public static final KeyMapping OPEN_KEY = new KeyMapping(
            "key.skymap.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, "key.categories.skymap");

    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent e) {
        e.register(OPEN_KEY);
    }
}
