package com.thelasttrain.creatures.boss;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.thelasttrain.LastTrain;
import com.thelasttrain.creatures.boss.brute.Brutes;
import com.thelasttrain.creatures.boss.colossus.Colossus;
import com.thelasttrain.creatures.boss.colossus.Marks;
import com.thelasttrain.train.TrainManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /lasttrain boss <brute|colossus> spawn|reveal|phase <n>|leave}, for filming and testing. Phases asked for here begin at once,
 * wherever the train is.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
final class BossCommands {
    private BossCommands() {}

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> colossus = Commands.literal("colossus")
            .then(Commands.literal("spawn").executes(c -> {
                if (TrainManager.get(level(c)).train() == null) {
                    c.getSource().sendFailure(Component.translatable("lasttrain.boss.no_train"));
                    return 0;
                }
                Colossus.get(level(c)).fight(Marks.NONE, -1, "colossus");
                return tell(c, true);
            }))
            .then(Commands.literal("reveal").executes(c -> {
                Colossus.get(level(c)).reveal(c.getSource().getPosition(), c.getSource().getRotation().y, "colossus");
                return tell(c, true);
            }))
            .then(Commands.literal("phase").then(Commands.argument("phase", IntegerArgumentType.integer(1, 4)).executes(c -> {
                if (TrainManager.get(level(c)).train() == null) {
                    c.getSource().sendFailure(Component.translatable("lasttrain.boss.no_train"));
                    return 0;
                }
                Colossus.get(level(c)).phase(IntegerArgumentType.getInteger(c, "phase"));
                return tell(c, true);
            })))
            .then(Commands.literal("leave").executes(c -> {
                Colossus.get(level(c)).leave();
                return tell(c, true);
            }));
        LiteralArgumentBuilder<CommandSourceStack> brute = Commands.literal("brute")
            .then(Commands.literal("spawn").executes(c -> {
                Brutes.get(level(c)).spawn(c.getSource().getPosition(), c.getSource().getRotation().y, null, "brute", true);
                return tell(c, false);
            }))
            .then(Commands.literal("phase").then(Commands.argument("phase", IntegerArgumentType.integer(1, 3)).executes(c -> {
                Brutes.get(level(c)).phase(IntegerArgumentType.getInteger(c, "phase"));
                return tell(c, false);
            })))
            .then(Commands.literal("leave").executes(c -> {
                Brutes.get(level(c)).clear();
                return tell(c, false);
            }));
        event.getDispatcher().register(Commands.literal("lasttrain")
            .then(Commands.literal("boss").requires(s -> s.hasPermission(2)).then(colossus).then(brute)));
    }

    private static ServerLevel level(CommandContext<CommandSourceStack> c) {
        return c.getSource().getServer().overworld();
    }

    private static int tell(CommandContext<CommandSourceStack> c, boolean colossus) {
        int phase = BossModule.phase(level(c), colossus);
        Component name = Component.translatable(colossus ? "entity.lasttrain.colossus" : "entity.lasttrain.brute");
        boolean there = colossus ? Colossus.get(level(c)).present() : phase > 0;
        c.getSource().sendSuccess(() -> there ? Component.translatable("lasttrain.boss.phase", name, phase) : Component.translatable("lasttrain.boss.gone", name), true);
        return 1;
    }
}
