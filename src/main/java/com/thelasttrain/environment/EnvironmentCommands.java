package com.thelasttrain.environment;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.Fx;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.core.WorldJournal;
import com.thelasttrain.rendering.fx.FxCatalog;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.CompoundTagArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** The effect and environment branches of {@code /lasttrain debug}. Brigadier merges them with the branches of other modules. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class EnvironmentCommands {
    private EnvironmentCommands() {}

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> debug = Commands.literal("debug");
        debug.then(Commands.literal("fx").requires(s -> s.hasPermission(2))
            .then(Commands.argument("effect", StringArgumentType.string())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(FxCatalog.ids().stream().map(i -> "\"" + i + "\""), b))
                .executes(c -> fire(c, new CompoundTag()))
                .then(Commands.argument("params", CompoundTagArgument.compoundTag()).executes(c -> fire(c, CompoundTagArgument.getCompoundTag(c, "params"))))));
        debug.then(Commands.literal("weather").requires(s -> s.hasPermission(2))
            .then(Commands.argument("name", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.stream.Stream.concat(Atmosphere.weathers().stream(), java.util.stream.Stream.of("auto")), b))
                .executes(c -> {
                    JsonObject p = new JsonObject();
                    p.addProperty("weather", StringArgumentType.getString(c, "name"));
                    p.addProperty("seconds", 3);
                    Environment.setWeather(new MissionContext(c.getSource().getLevel(), 0, "debug"), p);
                    return 1;
                })));
        debug.then(Commands.literal("collapse").requires(s -> s.hasPermission(2))
            .then(Commands.argument("zone", StringArgumentType.string())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(Anchors.all().stream().filter(Anchors.Anchor::journalZone).map(a -> "\"" + a.name() + "\""), b))
                .then(Commands.literal("restore").executes(c -> {
                    int n = WorldJournal.restoreZone(c.getSource().getLevel(), StringArgumentType.getString(c, "zone"));
                    c.getSource().sendSuccess(() -> Component.translatable("lasttrain.debug.restored", n), false);
                    return n;
                }))
                .then(Commands.argument("pattern", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(Collapses.patterns(), b))
                    .executes(c -> collapse(c, 0))
                    .then(Commands.argument("index", IntegerArgumentType.integer(0, 4)).executes(c -> collapse(c, IntegerArgumentType.getInteger(c, "index")))))));
        debug.then(Commands.literal("scenery").requires(s -> s.hasPermission(2))
            .then(Commands.argument("group", StringArgumentType.word())
                .then(Commands.argument("on", BoolArgumentType.bool()).executes(c -> {
                    Environment.get(c.getSource().getLevel()).setScenery(StringArgumentType.getString(c, "group"), BoolArgumentType.getBool(c, "on"));
                    return 1;
                }))));
        event.getDispatcher().register(Commands.literal("lasttrain").then(debug));
    }

    private static int collapse(CommandContext<CommandSourceStack> c, int index) {
        try {
            Environment.get(c.getSource().getLevel()).collapses.start(c.getSource().getLevel(), StringArgumentType.getString(c, "zone"),
                StringArgumentType.getString(c, "pattern"), index, 0);
            return 1;
        } catch (IllegalArgumentException e) {
            c.getSource().sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
    }

    /** Fires an effect at the block the caller looks at, for every player. */
    private static int fire(CommandContext<CommandSourceStack> c, CompoundTag params) {
        String id = StringArgumentType.getString(c, "effect");
        if (!id.startsWith("fx.")) {
            id = "fx." + id;
        }
        if (!FxCatalog.ids().contains(id)) {
            c.getSource().sendFailure(Component.translatable("lasttrain.debug.unknown_effect", id));
            return 0;
        }
        CommandSourceStack source = c.getSource();
        Vec3 at = source.getPosition();
        Vec3 normal = new Vec3(0, 1, 0);
        if (source.getEntity() != null) {
            HitResult hit = source.getEntity().pick(40, 1, false);
            at = hit.getLocation();
            if (hit instanceof net.minecraft.world.phys.BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
                normal = Vec3.atLowerCornerOf(b.getDirection().getNormal());
            }
        }
        Fx.play(source.getLevel(), id, FxTarget.world(at, normal), params);
        return 1;
    }
}
