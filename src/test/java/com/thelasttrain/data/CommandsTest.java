package com.thelasttrain.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.tree.CommandNode;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The {@code /lasttrain} commands of all modules together, as the server would register them. */
class CommandsTest {
    private static final Pattern IN_GUIDE = Pattern.compile("`/(lasttrain [^`]+)`");
    private static final CommandDispatcher<CommandSourceStack> ALL = new CommandDispatcher<>();

    @BeforeAll
    static void register() {
        NeoForge.EVENT_BUS.post(new RegisterCommandsEvent(ALL, Commands.CommandSelection.DEDICATED,
            CommandBuildContext.simple(VanillaRegistries.createLookup(), FeatureFlags.DEFAULT_FLAGS)));
    }

    private static CommandSourceStack someone(int level) {
        return new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, level, "someone", Component.literal("someone"), null, null);
    }

    private static CommandNode<CommandSourceStack> root() {
        CommandNode<CommandSourceStack> root = ALL.getRoot().getChild("lasttrain");
        Project.delivered(root != null, "the /lasttrain command");
        return root;
    }

    /**
     * Two modules may add to the same branch. Brigadier then keeps the permission check of whichever came first and forgets the other, and
     * the order is not fixed. So a branch that several modules share must be checked in each of them, or be safe without it.
     */
    @Test
    void playersWithoutRightsCanOnlyAskForTheStatus() {
        Set<String> open = new TreeSet<>();
        collect(root(), someone(0), "", open);
        open.remove("status");
        assertEquals(Set.of(), open, "commands any player could use");
    }

    private static void collect(CommandNode<CommandSourceStack> node, CommandSourceStack who, String path, Set<String> out) {
        for (CommandNode<CommandSourceStack> c : node.getChildren()) {
            if (c.canUse(who)) {
                String here = path.isEmpty() ? c.getName() : path + " " + c.getName();
                if (c.getCommand() != null) {
                    out.add(here);
                }
                collect(c, who, here, out);
            }
        }
    }

    /** Every example in the guides must be a command that exists. */
    @Test
    void theGuidesNameRealCommands() {
        Project.delivered(root().getChild("chapter") != null, "the main /lasttrain commands");
        Project.delivered(root().getChild("cinematic") != null, "/lasttrain cinematic");
        Map<String, String> wrong = new TreeMap<>();
        for (Path guide : Project.files(Project.ROOT.resolve("docs/guides"), ".md")) {
            Matcher m = IN_GUIDE.matcher(Project.read(guide));
            while (m.find()) {
                ParseResults<CommandSourceStack> r = ALL.parse(m.group(1), someone(4));
                if (r.getReader().canRead()) {
                    wrong.put(m.group(1), Project.name(guide) + ": not understood from \"" + r.getReader().getRemaining() + "\"");
                }
            }
        }
        assertEquals(Map.of(), wrong);
    }
}
