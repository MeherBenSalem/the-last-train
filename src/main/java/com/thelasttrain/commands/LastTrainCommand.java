package com.thelasttrain.commands;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ServerSettings;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.CrewSize;
import com.thelasttrain.director.Director;
import com.thelasttrain.missions.ChapterFiles;
import com.thelasttrain.missions.Missions;
import com.thelasttrain.missions.engine.Chapter;
import com.thelasttrain.missions.engine.ChapterSimulator;
import com.thelasttrain.missions.engine.MissionMachine;
import com.thelasttrain.narrative.RadioLine;
import com.thelasttrain.narrative.RadioLines;
import com.thelasttrain.persistence.CheckpointFiles;
import com.thelasttrain.persistence.Checkpoints;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** {@code /lasttrain}: everything a crew, a director and a camera operator need, except {@code cinematic}, which ui adds to the same root. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class LastTrainCommand {
    private static final int OPERATOR = 2;

    private LastTrainCommand() {}

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("lasttrain")
            .then(operator("start").executes(LastTrainCommand::start))
            .then(operator("pause").executes(c -> pause(c, true)))
            .then(operator("resume").executes(c -> pause(c, false)))
            .then(operator("reset").executes(LastTrainCommand::reset))
            .then(operator("chapter").then(Commands.argument("number", IntegerArgumentType.integer(1, ChapterFiles.COUNT)).executes(LastTrainCommand::chapter)))
            .then(operator("checkpoint").executes(c -> checkpoint(c, "manual"))
                .then(Commands.literal("list").executes(LastTrainCommand::checkpoints))
                .then(Commands.literal("save").then(Commands.argument("name", StringArgumentType.word())
                    .executes(c -> checkpoint(c, StringArgumentType.getString(c, "name").toLowerCase(Locale.ROOT))))))
            .then(operator("restore").executes(c -> restore(c, Checkpoints.LATEST))
                .then(Commands.argument("name", StringArgumentType.word()).suggests(names(c -> Checkpoints.names(c.getSource().getServer().overworld()).stream()))
                    .executes(c -> restore(c, StringArgumentType.getString(c, "name")))))
            .then(operator("director").executes(LastTrainCommand::director)
                .then(Commands.literal("on").executes(c -> encounters(c, true)))
                .then(Commands.literal("off").executes(c -> encounters(c, false)))
                .then(Commands.literal("intensity").then(Commands.argument("percent", IntegerArgumentType.integer(0, 200)).executes(LastTrainCommand::intensity)))
                .then(Commands.literal("seed").executes(c -> say(c, "command.lasttrain.seed", Long.toString(missions(c).seed())))
                    .then(Commands.argument("seed", LongArgumentType.longArg()).executes(LastTrainCommand::seed)))
                .then(Commands.literal("play").then(Commands.argument("encounter", StringArgumentType.word())
                    .suggests(names(c -> Director.encounterIds().stream())).executes(LastTrainCommand::encounter))))
            // fx adds to "debug" as well. When two trees meet, only one of the two requirements on the shared node counts, so every branch has its own.
            .then(Commands.literal("debug")
                .then(operator("problems").executes(LastTrainCommand::problems))
                .then(operator("skip").executes(LastTrainCommand::skip))
                .then(operator("objective").then(Commands.argument("id", StringArgumentType.word())
                    .suggests(names(c -> machine(c) == null ? Stream.empty() : machine(c).chapter().objectives().keySet().stream())).executes(LastTrainCommand::objective)))
                .then(operator("train").then(Commands.argument("s", DoubleArgumentType.doubleArg(80, 7690)).executes(LastTrainCommand::moveTrain)))
                .then(operator("wipe").executes(LastTrainCommand::wipe))
                .then(operator("radio").then(Commands.argument("line", StringArgumentType.word())
                    .suggests(names(c -> RadioLines.all().stream().map(RadioLine::id))).executes(LastTrainCommand::radio)))
                .then(operator("action").then(Commands.argument("json", StringArgumentType.greedyString()).executes(LastTrainCommand::action)))
                .then(operator("simulate").executes(LastTrainCommand::simulate)))
            .then(Commands.literal("status").executes(LastTrainCommand::status)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> operator(String name) {
        return Commands.literal(name).requires(s -> s.hasPermission(OPERATOR));
    }

    private static SuggestionProvider<CommandSourceStack> names(Function<CommandContext<CommandSourceStack>, Stream<String>> all) {
        return (c, b) -> SharedSuggestionProvider.suggest(all.apply(c), b);
    }

    private static Missions missions(CommandContext<CommandSourceStack> c) {
        return Missions.get(c.getSource().getServer().overworld());
    }

    private static MissionMachine machine(CommandContext<CommandSourceStack> c) {
        Missions m = missions(c);
        return m.running() ? m.machine() : null;
    }

    // Answers

    private static int say(CommandContext<CommandSourceStack> c, String key, Object... values) {
        c.getSource().sendSuccess(() -> Component.translatable(key, values), true);
        return 1;
    }

    private static int refuse(CommandContext<CommandSourceStack> c, String key, Object... values) {
        c.getSource().sendFailure(Component.translatable(key, values));
        return 0;
    }

    private static void line(CommandContext<CommandSourceStack> c, String key, Object... values) {
        c.getSource().sendSuccess(() -> Component.translatable(key, values).withStyle(ChatFormatting.GRAY), false);
    }

    private static void plain(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.GRAY), false);
    }

    private static int idle(CommandContext<CommandSourceStack> c) {
        return refuse(c, "command.lasttrain.not_running");
    }

    // The adventure

    private static int start(CommandContext<CommandSourceStack> c) {
        Missions m = missions(c);
        if (m.running()) {
            return refuse(c, "command.lasttrain.already_running", m.chapter());
        }
        return begun(c, m.start(), 1);
    }

    private static int chapter(CommandContext<CommandSourceStack> c) {
        int n = IntegerArgumentType.getInteger(c, "number");
        return begun(c, missions(c).begin(n), n);
    }

    private static int begun(CommandContext<CommandSourceStack> c, List<String> problems, int chapter) {
        if (!problems.isEmpty()) {
            refuse(c, "command.lasttrain.cannot_begin", chapter);
            problems.forEach(p -> c.getSource().sendFailure(Component.literal(p)));
            return 0;
        }
        int done = say(c, "command.lasttrain.begun", chapter, Component.translatable(ChapterFiles.get(chapter).title()), missions(c).players().size());
        c.getSource().sendSuccess(() -> crew(missions(c)), true);
        return done;
    }

    /** For how many players the adventure is set. */
    private static Component crew(Missions m) {
        int n = CrewSize.of(m.level());
        return Component.translatable(n > CrewSize.NORMAL ? "command.lasttrain.crew.large" : "command.lasttrain.crew.normal", n);
    }

    private static int pause(CommandContext<CommandSourceStack> c, boolean on) {
        Missions m = missions(c);
        if (!m.running()) {
            return idle(c);
        }
        if (m.paused() == on) {
            return refuse(c, on ? "command.lasttrain.already_paused" : "command.lasttrain.not_paused");
        }
        m.setPaused(on);
        return say(c, on ? "command.lasttrain.paused" : "command.lasttrain.resumed");
    }

    private static int reset(CommandContext<CommandSourceStack> c) {
        missions(c).reset();
        return say(c, "command.lasttrain.reset");
    }

    // Checkpoints

    private static int checkpoint(CommandContext<CommandSourceStack> c, String name) {
        Missions m = missions(c);
        if (!m.running()) {
            return idle(c);
        }
        if (!CheckpointFiles.isName(name) || name.equals(Checkpoints.LATEST)) {
            return refuse(c, "command.lasttrain.bad_name", name);
        }
        Checkpoints.save(m.level(), name, m.chapter());
        return say(c, "command.lasttrain.checkpoint", name);
    }

    private static int checkpoints(CommandContext<CommandSourceStack> c) {
        List<String> names = Checkpoints.names(missions(c).level());
        if (names.isEmpty()) {
            return refuse(c, "command.lasttrain.no_checkpoints");
        }
        line(c, "command.lasttrain.checkpoints", String.join(", ", names));
        return names.size();
    }

    private static int restore(CommandContext<CommandSourceStack> c, String name) {
        Checkpoints.Result r = missions(c).restore(name);
        if (!r.restored()) {
            return refuse(c, "command.lasttrain.cannot_restore", name);
        }
        say(c, "command.lasttrain.restored", r.id(), r.chapter());
        if (!r.problems().isEmpty()) {
            refuse(c, "command.lasttrain.restored_partly", String.join(", ", r.problems()));
        }
        return 1;
    }

    // The director

    private static int director(CommandContext<CommandSourceStack> c) {
        Missions m = missions(c);
        if (!m.running()) {
            return idle(c);
        }
        Director.get(m.level()).report().forEach(l -> plain(c, l));
        return 1;
    }

    private static int encounters(CommandContext<CommandSourceStack> c, boolean on) {
        Director.get(missions(c).level()).setEnabled(on);
        return say(c, on ? "command.lasttrain.encounters_on" : "command.lasttrain.encounters_off");
    }

    private static int intensity(CommandContext<CommandSourceStack> c) {
        int percent = IntegerArgumentType.getInteger(c, "percent");
        ServerSettings.setDirectorIntensity(percent / 100F);
        return say(c, "command.lasttrain.intensity", percent);
    }

    private static int seed(CommandContext<CommandSourceStack> c) {
        long seed = LongArgumentType.getLong(c, "seed");
        missions(c).setSeed(seed);
        return say(c, "command.lasttrain.seed", Long.toString(seed));
    }

    private static int encounter(CommandContext<CommandSourceStack> c) {
        String id = StringArgumentType.getString(c, "encounter");
        Missions m = missions(c);
        if (!m.running()) {
            return idle(c);
        }
        return Director.get(m.level()).force(m, id) ? say(c, "command.lasttrain.encounter", id) : refuse(c, "command.lasttrain.unknown", id);
    }

    // Debugging and retakes

    private static int problems(CommandContext<CommandSourceStack> c) {
        ChapterFiles.errors().forEach(e -> c.getSource().sendFailure(Component.literal(e)));
        ChapterFiles.missing().forEach(e -> plain(c, e));
        missions(c).failures().forEach(e -> plain(c, e));
        if (ChapterFiles.errors().isEmpty() && ChapterFiles.missing().isEmpty() && missions(c).failures().isEmpty()) {
            return say(c, "command.lasttrain.no_problems");
        }
        return 1;
    }

    private static int skip(CommandContext<CommandSourceStack> c) {
        MissionMachine m = machine(c);
        if (m == null) {
            return idle(c);
        }
        String step = m.step();
        m.forceStep();
        return say(c, "command.lasttrain.skipped", step);
    }

    private static int objective(CommandContext<CommandSourceStack> c) {
        MissionMachine m = machine(c);
        String id = StringArgumentType.getString(c, "id");
        if (m == null) {
            return idle(c);
        }
        if (!m.chapter().objectives().containsKey(id)) {
            return refuse(c, "command.lasttrain.unknown", id);
        }
        m.completeObjective(id);
        return say(c, "command.lasttrain.objective_done", id);
    }

    private static int moveTrain(CommandContext<CommandSourceStack> c) {
        Train t = TrainManager.get(missions(c).level()).train();
        if (t == null) {
            return refuse(c, "command.lasttrain.no_train");
        }
        double s = DoubleArgumentType.getDouble(c, "s");
        t.relocate(s);
        return say(c, "command.lasttrain.train_moved", String.format(Locale.ROOT, "%.0f", s));
    }

    private static int wipe(CommandContext<CommandSourceStack> c) {
        if (!missions(c).running()) {
            return idle(c);
        }
        missions(c).wipe();
        return say(c, "command.lasttrain.wiped");
    }

    private static int radio(CommandContext<CommandSourceStack> c) {
        String line = StringArgumentType.getString(c, "line");
        return missions(c).radio().play(line, true) ? say(c, "command.lasttrain.radio", line) : refuse(c, "command.lasttrain.unknown", line);
    }

    private static int action(CommandContext<CommandSourceStack> c) {
        try {
            JsonObject o = JsonParser.parseString(StringArgumentType.getString(c, "json")).getAsJsonObject();
            String id = o.get("action").getAsString();
            if (!ActionRegistry.ids().contains(id)) {
                return refuse(c, "command.lasttrain.unknown", id);
            }
            return missions(c).run(id, o) ? say(c, "command.lasttrain.action", id) : refuse(c, "command.lasttrain.action_failed", id);
        } catch (JsonParseException | IllegalStateException | NullPointerException e) {
            return refuse(c, "command.lasttrain.bad_json");
        }
    }

    /** Plays all chapters without the game, on another thread. */
    private static int simulate(CommandContext<CommandSourceStack> c) {
        Map<Integer, Chapter> chapters = ChapterFiles.all();
        say(c, "command.lasttrain.simulating");
        CompletableFuture.supplyAsync(() -> ChapterSimulator.report(ChapterSimulator.simulate(chapters, 6)), Util.backgroundExecutor())
            .whenCompleteAsync((lines, e) -> {
                if (e != null) {
                    LastTrain.LOG.error("The simulation failed", e);
                    c.getSource().sendFailure(Component.literal(e.toString()));
                } else {
                    lines.stream().filter(l -> !l.startsWith("chapter ")).forEach(l -> plain(c, l));
                }
            }, c.getSource().getServer());
        return 1;
    }

    // Status

    private static int status(CommandContext<CommandSourceStack> c) {
        Missions m = missions(c);
        if (m.status() == Missions.Status.IDLE || m.machine() == null && m.running()) {
            line(c, "command.lasttrain.status.idle");
            ChapterFiles.errors().forEach(e -> plain(c, e));
            return 0;
        }
        int seconds = (int) m.secondsInChapter();
        line(c, m.running() ? m.paused() ? "command.lasttrain.status.paused" : "command.lasttrain.status.running" : "command.lasttrain.status.ended",
            m.chapter(), Component.translatable(ChapterFiles.get(m.chapter()).title()), String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60));
        c.getSource().sendSuccess(() -> crew(m), false);
        MissionMachine machine = m.machine();
        if (m.running()) {
            line(c, "command.lasttrain.status.step", machine.step(), m.sequence() == null ? "-" : m.sequence());
            machine.shown().forEach(o -> c.getSource().sendSuccess(() -> Component.literal(machine.isDone(o.id()) ? "  [x] " : "  [ ] ")
                .append(Component.translatable(o.text())).append(o.progress() == null ? "" : " " + machine.progress(o) + "/" + o.progress().goal())
                .append(" (" + o.id() + ")").withStyle(ChatFormatting.GRAY), false));
        }
        Train t = m.train();
        if (t != null) {
            line(c, "command.lasttrain.status.train", String.format(Locale.ROOT, "%.0f", t.s()), String.format(Locale.ROOT, "%.1f", t.speedMetresPerSecond()),
                Math.round(t.value("fuel") * 100), t.barrierNames().isEmpty() ? "-" : String.join(", ", t.barrierNames()));
        }
        for (ServerPlayer p : m.players()) {
            plain(c, "  " + p.getScoreboardName() + String.format(Locale.ROOT, " %.0f health, %s", p.getHealth(),
                com.thelasttrain.physics.TrainPhysics.ride(p).carriage >= 0 ? "aboard carriage " + com.thelasttrain.physics.TrainPhysics.ride(p).carriage : "on foot"));
        }
        List<String> names = Checkpoints.names(m.level());
        line(c, "command.lasttrain.checkpoints", names.isEmpty() ? "-" : String.join(", ", names));
        return m.chapter();
    }
}
