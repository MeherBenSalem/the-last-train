package com.thelasttrain.creatures.boss;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.core.ConditionRegistry;
import com.thelasttrain.core.Fx;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.creatures.boss.brute.BruteEntity;
import com.thelasttrain.creatures.boss.brute.Brutes;
import com.thelasttrain.creatures.boss.colossus.Colossus;
import com.thelasttrain.creatures.boss.colossus.ColossusEntity;
import com.thelasttrain.creatures.boss.colossus.ColossusPayload;
import com.thelasttrain.creatures.boss.colossus.Marks;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Brute and the Colossus. Chapters use the actions {@code spawn_boss} and {@code boss_phase} and the condition {@code boss_phase}; other
 * code uses {@link Colossus#get} and {@link Brutes}.
 */
public final class BossModule {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, LastTrain.MOD_ID);

    public static final Supplier<EntityType<ColossusEntity>> COLOSSUS = ENTITIES.register("colossus", () ->
        EntityType.Builder.<ColossusEntity>of(ColossusEntity::new, MobCategory.MISC)
            .sized(6, 14).eyeHeight(12).fireImmune().noSave().noSummon().clientTrackingRange(20).updateInterval(Integer.MAX_VALUE).build("colossus"));
    public static final Supplier<EntityType<BruteEntity>> BRUTE = ENTITIES.register("brute", () ->
        EntityType.Builder.of(BruteEntity::new, MobCategory.MONSTER)
            .sized(2.3F, 3.4F).eyeHeight(3.0F).fireImmune().noSave().clientTrackingRange(10).updateInterval(2).build("brute"));

    private BossModule() {}

    public static void init(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(BRUTE.get(), BruteEntity.attributes().build()));
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1")
            .playToClient(ColossusPayload.TYPE, ColossusPayload.CODEC, (p, context) -> ColossusEntity.ClientState.accept(p)));
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
                guarded("Colossus", Colossus.get(level)::tick, Colossus.get(level)::leave);
                guarded("Brute", Brutes.get(level)::tick, Brutes.get(level)::clear);
            }
        });
        CheckpointParticipant.register(new Colossus.Checkpoint());
        CheckpointParticipant.register(new Brutes.Checkpoint());
        ActionRegistry.register("spawn_boss", BossModule::spawn);
        ActionRegistry.register("boss_phase", (context, p) -> {
            int phase = GsonHelper.getAsInt(p, "phase");
            if (colossus(p)) {
                Colossus.get(context.level()).phase(phase);
            } else {
                Brutes.get(context.level()).phase(phase);
            }
        });
        ConditionRegistry.register("boss_phase", (context, p) -> phase(context.level(), colossus(p)) >= GsonHelper.getAsInt(p, "at_least"));
    }

    /** A fault in a boss must not end the adventure: it is reported in full, and the boss leaves, so that the crew can go on. */
    private static void guarded(String boss, Runnable tick, Runnable leave) {
        try {
            tick.run();
        } catch (RuntimeException e) {
            LastTrain.LOG.error("The {} has failed and leaves", boss, e);
            leave.run();
        }
    }

    private static boolean colossus(JsonObject p) {
        String id = GsonHelper.getAsString(p, "boss_id");
        return switch (id) {
            case "colossus" -> true;
            case "brute" -> false;
            default -> throw new IllegalArgumentException("Unknown boss: " + id);
        };
    }

    /** Phase a boss is in, starting at 1, or 0 when it is not there or takes no part in a fight. */
    public static int phase(ServerLevel level, boolean colossus) {
        return colossus ? Colossus.get(level).state().phase : Brutes.get(level).phase();
    }

    private static void spawn(MissionContext context, JsonObject p) {
        Anchors.Anchor at = Anchors.get(GsonHelper.getAsString(p, "anchor"));
        boolean colossus = colossus(p);
        String tag = GsonHelper.getAsString(p, "tag", colossus ? "colossus" : "brute");
        String mode = GsonHelper.getAsString(p, "mode", "fight");
        if (!mode.equals("fight") && !mode.equals("reveal")) {
            throw new IllegalArgumentException("Unknown spawn_boss mode: " + mode);
        }
        if (!colossus) {
            String arena = null;
            for (JsonElement e : GsonHelper.getAsJsonArray(p, "lane_anchors", new com.google.gson.JsonArray())) {
                arena = e.getAsString();
            }
            Brutes.get(context.level()).spawn(at, arena == null ? null : Anchors.get(arena), tag, GsonHelper.getAsBoolean(p, "plates", true));
        } else if (mode.equals("reveal")) {
            Colossus.get(context.level()).reveal(at.pos(), at.yaw(), tag);
        } else {
            Colossus.get(context.level()).fight(Marks.ofMap(), at.side() >= 0 ? 1 : -1, tag);
        }
    }

    // ------------------------------------------------------------------ shared effects

    /** Pieces of a block that a boss has smashed. */
    public static void debris(ServerLevel level, Vec3 at, BlockState block, Vec3 way) {
        CompoundTag p = new CompoundTag();
        p.putString("block", BuiltInRegistries.BLOCK.getKey(block.getBlock()).toString());
        p.putFloat("radius", 1.5F);
        Fx.play(level, "fx.falling_debris", FxTarget.world(at, way), p);
    }
}
