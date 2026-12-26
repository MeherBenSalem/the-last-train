package com.thelasttrain.worldgen;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.worldgen.block.PropMode;
import java.util.Arrays;
import java.util.Collection;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** /ltmap: go to a map anchor, and try gates and props. For operators. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
final class MapCommand {
    private static final DynamicCommandExceptionType UNKNOWN = new DynamicCommandExceptionType(n -> Component.translatable("command.lasttrain.map.unknown_anchor", n));

    private MapCommand() {}

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        Supplier<Collection<String>> all = () -> Anchors.all().stream().map(Anchors.Anchor::name).toList();
        Supplier<Collection<String>> gates = () -> BlockerDef.all().keySet();
        event.getDispatcher().register(Commands.literal("ltmap").requires(s -> s.hasPermission(2))
            .then(Commands.literal("goto").then(anchor(all).executes(c -> {
                Anchors.Anchor a = Anchors.get(name(c, all));
                Vec3 p = a.pos();
                c.getSource().getPlayerOrException().teleportTo(c.getSource().getLevel(), p.x, p.y, p.z, Set.of(), a.yaw(), 0);
                return 1;
            })))
            .then(Commands.literal("open").then(anchor(gates).executes(c -> {
                Blockers.clear(c.getSource().getLevel(), name(c, gates), false);
                return 1;
            })))
            .then(Commands.literal("close").then(anchor(gates).executes(c -> {
                Blockers.set(c.getSource().getLevel(), name(c, gates), false);
                return 1;
            })))
            .then(Commands.literal("prop").then(anchor(all).then(Commands.argument("mode", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(PropMode.values()).map(PropMode::getSerializedName), b))
                .executes(c -> prop(c, name(c, all), 2.5))
                .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0, 512)).executes(c -> prop(c, name(c, all), DoubleArgumentType.getDouble(c, "radius"))))))));
    }

    private static int prop(CommandContext<CommandSourceStack> c, String anchor, double radius) throws CommandSyntaxException {
        String mode = StringArgumentType.getString(c, "mode");
        if (Arrays.stream(PropMode.values()).noneMatch(m -> m.getSerializedName().equals(mode))) {
            throw UNKNOWN.create(mode);
        }
        WorldProps.set(c.getSource().getLevel(), anchor, radius, PropMode.byName(mode));
        return 1;
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> anchor(Supplier<Collection<String>> names) {
        return Commands.argument("anchor", StringArgumentType.string()).suggests((c, b) -> SharedSuggestionProvider.suggest(names.get(), b));
    }

    private static String name(CommandContext<CommandSourceStack> c, Supplier<Collection<String>> known) throws CommandSyntaxException {
        String n = StringArgumentType.getString(c, "anchor");
        if (!known.get().contains(n)) {
            throw UNKNOWN.create(n);
        }
        return n;
    }
}
