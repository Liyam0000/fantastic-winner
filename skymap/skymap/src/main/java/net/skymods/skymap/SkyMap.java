package net.skymods.skymap;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.skymods.skymap.network.MapNetwork;

@Mod(SkyMap.MODID)
public class SkyMap {
    public static final String MODID = "skymap";
    public static final Logger LOG = LogManager.getLogger("SkyMap");

    public SkyMap() {
        // Mod serveur : un client sans le mod peut se connecter, et inversement.
        ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> IExtensionPoint.DisplayTest.IGNORESERVERONLY, (a, b) -> true));
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, SkyMapConfig.SPEC);
        FMLJavaModLoadingContext.get().getModEventBus().addListener(
                (FMLCommonSetupEvent e) -> e.enqueueWork(MapNetwork::register));
    }
}
