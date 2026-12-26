package com.thelasttrain.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import com.thelasttrain.worldgen.block.ConnectingBlock;
import com.thelasttrain.worldgen.block.DecalBlock;
import com.thelasttrain.worldgen.block.EdgeBlock;
import com.thelasttrain.worldgen.block.GateBlocks;
import com.thelasttrain.worldgen.block.LayerBlock;
import com.thelasttrain.worldgen.block.MountedBlock;
import com.thelasttrain.worldgen.block.PropBlock;
import com.thelasttrain.worldgen.block.SimpleBlocks;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registers every block of lasttrain/blocks.json, the list that tools/modelkit/map writes and the map builder reads. */
public final class MapBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(LastTrain.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(LastTrain.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, LastTrain.MOD_ID);
    private static final Map<String, DeferredBlock<Block>> ALL = new LinkedHashMap<>();
    static final JsonObject DATA = read();

    private MapBlocks() {}

    private static JsonObject read() {
        try (InputStream in = MapBlocks.class.getResourceAsStream("/lasttrain/blocks.json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void init(IEventBus modBus) {
        for (Map.Entry<String, JsonElement> e : DATA.getAsJsonObject("blocks").entrySet()) {
            String name = e.getKey();
            JsonObject def = e.getValue().getAsJsonObject();
            DeferredBlock<Block> block = BLOCKS.register(name, () -> create(def));
            ALL.put(name, block);
            // Items live under block/, so that no other team's item can have the same id.
            ITEMS.register("block/" + name, () -> new BlockItem(block.get(), new Item.Properties()));
        }
        TABS.register("map_blocks", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.lasttrain.map_blocks"))
            .icon(() -> get("hazard_panel").asItem().getDefaultInstance())
            .displayItems((params, out) -> ALL.values().forEach(b -> out.accept(b.get()))).build());
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }

    public static Block get(String name) {
        DeferredBlock<Block> b = ALL.get(name);
        if (b == null) {
            throw new IllegalArgumentException("Unknown map block: " + name);
        }
        return b.get();
    }

    public static Collection<String> names() {
        return Collections.unmodifiableCollection(ALL.keySet());
    }

    private static Block create(JsonObject def) {
        String kind = def.get("kind").getAsString();
        BlockBehaviour.Properties p = properties(def, kind);
        return switch (kind) {
            case "cube" -> new Block(p);
            case "axis" -> new SimpleBlocks.Beam(p, def.has("shape") ? shape(def.getAsJsonArray("shape")) : Shapes.block());
            case "flat_axis" -> new SimpleBlocks.FlatAxis(p);
            case "stairs" -> new StairBlock(get(def.get("base").getAsString()).defaultBlockState(), p);
            case "slab" -> new SlabBlock(p);
            case "layers" -> LayerBlock.create(p, def.get("layers").getAsInt());
            case "pane" -> new SimpleBlocks.Pane(p);
            case "pipe" -> new ConnectingBlock(p, def.get("radius").getAsFloat() / 16);
            case "multiface" -> new DecalBlock(p);
            case "cross" -> new SimpleBlocks.Plant(p);
            case "plate" -> new SimpleBlocks.Plate(p, def.get("thickness").getAsInt());
            case "edge" -> new EdgeBlock(p, def.get("height").getAsInt());
            case "ladder" -> new SimpleBlocks.Ladder(p);
            case "door" -> new SimpleBlocks.Door(p);
            case "mounted" -> MountedBlock.create(p, def);
            case "prop" -> PropBlock.create(p, def);
            case "gate_core" -> new GateBlocks.Core(p);
            case "invisible" -> new GateBlocks.Solid(p);
            default -> throw new IllegalStateException("Unknown kind of map block: " + kind);
        };
    }

    private static BlockBehaviour.Properties properties(JsonObject def, String kind) {
        String sound = def.get("sound").getAsString();
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of().strength(def.get("strength").getAsFloat(), 1200).noLootTable().pushReaction(PushReaction.BLOCK)
            .instrument(NoteBlockInstrument.BASEDRUM).isValidSpawn((s, l, pos, t) -> true)
            .sound(switch (sound) {
                case "metal" -> SoundType.METAL;
                case "glass" -> SoundType.GLASS;
                case "gravel" -> SoundType.GRAVEL;
                case "wood" -> SoundType.WOOD;
                case "cloth" -> SoundType.WOOL;
                case "slime" -> SoundType.SLIME_BLOCK;
                case "grass" -> SoundType.GRASS;
                default -> SoundType.STONE;
            });
        if (def.has("collision") && !def.get("collision").getAsBoolean()) {
            p.noCollission();
        }
        boolean solid = kind.equals("cube") || kind.equals("flat_axis") || kind.equals("slab") || kind.equals("stairs") && !def.has("see_through")
            || kind.equals("axis") && !def.has("shape") || kind.equals("layers");
        if (!solid) {
            p.noOcclusion().isSuffocating((s, l, pos) -> false).isViewBlocking((s, l, pos) -> false).isRedstoneConductor((s, l, pos) -> false);
        }
        if (def.has("light")) {
            int light = def.get("light").getAsInt();
            p.lightLevel(s -> light);
        } else if (def.has("light_by_mode")) {
            JsonArray levels = def.getAsJsonArray("light_by_mode");
            int[] by = new int[levels.size()];
            for (int i = 0; i < by.length; i++) {
                by[i] = levels.get(i).getAsInt();
            }
            boolean parts = def.has("parts") && def.get("parts").getAsInt() > 1;
            // A large prop shines from its first two blocks only, which is enough and keeps lighting updates small.
            p.lightLevel(s -> parts && PropBlock.partOf(s) > 1 ? 0 : by[Math.min(s.getValue(PropBlock.MODE).ordinal(), by.length - 1)]);
        }
        return p;
    }

    /** Boxes in 1/16 block: [[x0, y0, z0, x1, y1, z1], ...]. */
    public static VoxelShape shape(JsonArray boxes) {
        VoxelShape out = Shapes.empty();
        for (JsonElement e : boxes) {
            JsonArray b = e.getAsJsonArray();
            out = Shapes.or(out, Block.box(b.get(0).getAsDouble(), b.get(1).getAsDouble(), b.get(2).getAsDouble(),
                b.get(3).getAsDouble(), b.get(4).getAsDouble(), b.get(5).getAsDouble()));
        }
        return out;
    }
}
