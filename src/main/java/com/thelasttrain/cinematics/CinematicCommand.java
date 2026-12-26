package com.thelasttrain.cinematics;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ServerSettings;
import com.thelasttrain.core.Anchors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * {@code /lasttrain cinematic}. The branch checks its own permission; the {@code /lasttrain} root stays open for other modules.
 *
 * <pre>
 * on|off [player]                 take someone out of the adventure to film, or put them back
 * goto &lt;bookmark&gt;                 move the camera to a *.cam_* place or any other map anchor
 * shot [bookmark] [width height]  high-resolution picture without interface
 * play &lt;path&gt; | stop              run a saved camera path
 * slowmo &lt;percent&gt;                5 to 100
 * </pre>
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class CinematicCommand {
    private CinematicCommand() {}

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("cinematic").requires(s -> s.hasPermission(ServerSettings.recordingPermission()));
        root.then(Commands.literal("on").executes(c -> film(c, c.getSource().getPlayerOrException(), true))
            .then(Commands.argument("player", EntityArgument.player()).executes(c -> film(c, EntityArgument.getPlayer(c, "player"), true))));
        root.then(Commands.literal("off").executes(c -> film(c, c.getSource().getPlayerOrException(), false))
            .then(Commands.argument("player", EntityArgument.player()).executes(c -> film(c, EntityArgument.getPlayer(c, "player"), false))));
        root.then(Commands.literal("goto").then(bookmark().executes(c -> order(c, "goto", place(c), 0, 0))));
        root.then(Commands.literal("shot").executes(c -> order(c, "shot", "", 0, 0))
            .then(bookmark().executes(c -> order(c, "shot", place(c), 0, 0))
                .then(Commands.argument("width", IntegerArgumentType.integer(320, 16384))
                    .then(Commands.argument("height", IntegerArgumentType.integer(180, 16384))
                        .executes(c -> order(c, "shot", place(c), IntegerArgumentType.getInteger(c, "width"), IntegerArgumentType.getInteger(c, "height")))))));
        root.then(Commands.literal("play").then(Commands.argument("path", StringArgumentType.greedyString())
            .executes(c -> order(c, "play", StringArgumentType.getString(c, "path"), 0, 0))));
        root.then(Commands.literal("stop").executes(c -> order(c, "stop", "", 0, 0)));
        root.then(Commands.literal("slowmo").then(Commands.argument("percent", IntegerArgumentType.integer(5, 100)).executes(c -> {
            ServerPlayer p = operator(c);
            if (p == null) {
                return 0;
            }
            int percent = IntegerArgumentType.getInteger(c, "percent");
            Component refused = SlowMotion.set(p, percent / 100F);
            if (refused != null) {
                c.getSource().sendFailure(refused);
                return 0;
            }
            c.getSource().sendSuccess(() -> Component.translatable("studio.lasttrain.speed", percent), true);
            return 1;
        })));
        event.getDispatcher().register(Commands.literal("lasttrain").then(root));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> bookmark() {
        return Commands.argument("bookmark", StringArgumentType.word()).suggests((c, b) ->
            SharedSuggestionProvider.suggest(Anchors.all().stream().map(Anchors.Anchor::name).filter(n -> n.contains(".cam_")), b));
    }

    private static String place(CommandContext<CommandSourceStack> c) {
        return StringArgumentType.getString(c, "bookmark");
    }

    private static int film(CommandContext<CommandSourceStack> c, ServerPlayer p, boolean on) {
        boolean changed = on ? RecordingMode.enter(p) : RecordingMode.leave(p);
        String key = on ? changed ? "started" : "already" : changed ? "stopped" : "not_filming";
        if (changed) {
            c.getSource().sendSuccess(() -> Component.translatable("studio.lasttrain." + key, p.getDisplayName()), true);
            return 1;
        }
        c.getSource().sendFailure(Component.translatable("studio.lasttrain." + key, p.getDisplayName()));
        return 0;
    }

    private static ServerPlayer operator(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        if (!RecordingMode.isOperator(p)) {
            c.getSource().sendFailure(Component.translatable("studio.lasttrain.first"));
            return null;
        }
        return p;
    }

    private static int order(CommandContext<CommandSourceStack> c, String verb, String name, int a, int b) throws CommandSyntaxException {
        ServerPlayer p = operator(c);
        if (p == null) {
            return 0;
        }
        if (!verb.equals("play") && !name.isEmpty() && !Anchors.exists(name)) {
            c.getSource().sendFailure(Component.translatable("studio.lasttrain.no_bookmark", name));
            return 0;
        }
        PacketDistributor.sendToPlayer(p, new StudioPayloads.Order(verb, name, a, b));
        return 1;
    }
}
