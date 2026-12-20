package net.skymods.skymap;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = SkyMap.MODID)
public final class SkyMapCommands {
    private SkyMapCommands() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent e) {
        CommandDispatcher<CommandSourceStack> d = e.getDispatcher();
        d.register(Commands.literal("skymap")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("url").executes(ctx -> {
                    String msg = MapRuntime.running()
                            ? "Carte : http://<ip-du-serveur>:" + SkyMapConfig.PORT.get() + "/"
                            : "La carte web n'est pas démarrée (voir les logs).";
                    ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                    return 1;
                }))
                .then(Commands.literal("entities").executes(ctx -> {
                    var src = ctx.getSource();
                    java.util.Set<String> ids = new java.util.TreeSet<>();
                    for (var e : src.getLevel().getEntities((net.minecraft.world.entity.Entity) null,
                            new net.minecraft.world.phys.AABB(src.getPosition(), src.getPosition()).inflate(96),
                            x -> !(x instanceof net.minecraft.server.level.ServerPlayer))) {
                        var key = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
                        if (key != null && !"minecraft".equals(key.getNamespace())) {
                            ids.add(key + (MapRuntime.isAircraft(e) ? " (affiché)" : ""));
                        }
                    }
                    String msg = ids.isEmpty() ? "Aucune entité de mod dans un rayon de 96 blocs."
                            : "Entités de mods proches : " + String.join(", ", ids);
                    src.sendSuccess(() -> Component.literal(msg), false);
                    return ids.size();
                }))
                .then(Commands.literal("refresh")
                        .executes(ctx -> refresh(ctx.getSource(), 12))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1, 32))
                                .executes(ctx -> refresh(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "radius"))))));
    }

    private static int refresh(CommandSourceStack src, int radius) {
        if (!MapRuntime.running()) {
            src.sendFailure(Component.literal("La carte web n'est pas démarrée."));
            return 0;
        }
        MapRuntime.renderAroundPlayers(src.getServer(), radius);
        src.sendSuccess(() -> Component.literal("Chunks chargés autour des joueurs rendus (rayon " + radius + ")."), true);
        return 1;
    }
}
