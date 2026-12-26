package com.thelasttrain.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ServerSettings;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.interaction.Interactable;
import com.thelasttrain.interaction.Interactions;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainView;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Nobody dies during the adventure. A player who runs out of health goes down, crawls, and gets up when a teammate holds the use key on
 * them. {@link #isDown} works on both sides; everything else belongs to the server.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class Downed {
    /**
     * What clients see.
     *
     * @param down crawling and waiting for help
     * @param vulnerable ticks of weakness left after getting up; clients only learn when it starts and ends
     * @param revive progress of a teammate's help, 0 to 1
     */
    public record State(boolean down, int vulnerable, float revive) {
        static final State NONE = new State(false, 0, 0);
        static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.fieldOf("down").forGetter(State::down),
            Codec.INT.fieldOf("vulnerable").forGetter(State::vulnerable)).apply(i, (d, v) -> new State(d, v, 0)));
        static final StreamCodec<ByteBuf, State> STREAM = StreamCodec.composite(
            ByteBufCodecs.BOOL, State::down, ByteBufCodecs.VAR_INT, State::vulnerable, ByteBufCodecs.FLOAT, State::revive, State::new);
    }

    private static final class Help {
        Interactable interactable;
        int carriage = -2;
        int lastHeld = -100;
        boolean kit;
    }

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, LastTrain.MOD_ID);
    private static final Supplier<AttachmentType<State>> STATE = ATTACHMENTS.register("downed", () ->
        AttachmentType.builder(() -> State.NONE).serialize(State.CODEC).sync(State.STREAM).build());
    private static final ResourceLocation MODIFIER = LastTrain.id("downed");
    /** Vanilla already slows a crawling player to this share of walking speed. */
    private static final float VANILLA_CRAWL = 0.3F;

    private static final Map<UUID, Help> HELP = new HashMap<>();
    /** Ticks left of each player's weakness; the attachment only changes when it starts or ends. */
    private static final Map<UUID, Integer> WEAK = new HashMap<>();
    private static int allDown;

    private Downed() {}

    static void init(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
    }

    // ------------------------------------------------------------------ questions

    public static State state(Player p) {
        return p.getData(STATE);
    }

    public static boolean isDown(Player p) {
        return state(p).down;
    }

    /** True for the short time after getting up in which hits hurt more. */
    public static boolean isVulnerable(Player p) {
        return state(p).vulnerable > 0;
    }

    // ------------------------------------------------------------------ changes

    /** Puts a player down. Does nothing when they already are. */
    public static void down(ServerPlayer p) {
        p.setHealth(1);
        if (isDown(p)) {
            return;
        }
        p.setData(STATE, new State(true, 0, 0));
        WEAK.remove(p.getUUID());
        p.stopUsingItem();
        p.stopRiding();
        p.clearFire();
        p.setSprinting(false);
        apply(p);
        for (Mob m : p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48), m -> m.getTarget() == p)) {
            m.setTarget(null);
        }
        CombatSounds.at(p, "player.downed", 1, 1);
        NeoForge.EVENT_BUS.post(new LastTrainEvent.PlayerDowned(p));
    }

    /** Gets a player up after help from a teammate, with the weakness that follows. */
    public static void revive(ServerPlayer p, @Nullable ServerPlayer rescuer, boolean withKit) {
        if (!isDown(p)) {
            return;
        }
        Tuning.Downed t = Tuning.downed();
        WEAK.put(p.getUUID(), t.vulnerableTicks());
        up(p, new State(false, t.vulnerableTicks(), 0), withKit ? t.medicalKitHealth() : t.revivedHealth());
        CombatSounds.at(p, "player.revived", 1, 1);
        NeoForge.EVENT_BUS.post(new LastTrainEvent.PlayerRevived(p, rescuer));
    }

    /** Gets a player up unharmed and without weakness. For checkpoints and commands; posts no event. */
    public static void standUp(ServerPlayer p) {
        WEAK.remove(p.getUUID());
        up(p, State.NONE, p.getMaxHealth());
    }

    /** {@link #standUp} for everyone. The missions module calls this when it restores a checkpoint. */
    public static void standUpAll(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(Downed::standUp);
        allDown = 0;
    }

    private static void up(ServerPlayer p, State state, float health) {
        p.setData(STATE, state);
        p.setHealth(Math.min(health, p.getMaxHealth()));
        dropHelp(p);
        apply(p);
    }

    /** Pose and attributes follow the state. Called on every change and after login. */
    private static void apply(ServerPlayer p) {
        State s = state(p);
        p.setForcedPose(s.down ? Pose.SWIMMING : null);
        float speed = s.down ? Math.min(1, Tuning.downed().crawlSpeed() / VANILLA_CRAWL) : s.vulnerable > 0 ? Tuning.downed().vulnerableSpeed() : 1;
        modify(p, Attributes.MOVEMENT_SPEED, speed - 1);
        modify(p, Attributes.JUMP_STRENGTH, s.down ? -1 : 0);
    }

    private static void modify(ServerPlayer p, Holder<Attribute> attribute, double amount) {
        AttributeInstance a = p.getAttribute(attribute);
        if (a != null) {
            a.removeModifier(MODIFIER);
            if (amount != 0) {
                a.addTransientModifier(new AttributeModifier(MODIFIER, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
    }

    // ------------------------------------------------------------------ rescue

    /** The id of the interaction with which others help this player up. */
    public static String helpId(Player p) {
        return "downed/" + p.getScoreboardName();
    }

    private static void dropHelp(ServerPlayer p) {
        if (HELP.remove(p.getUUID()) != null) {
            Interactions.remove(helpId(p));
        }
    }

    /** Keeps the rescue interaction on the crawling player, in the frame of the carriage they are in. */
    private static void offerHelp(ServerPlayer p) {
        Help h = HELP.computeIfAbsent(p.getUUID(), k -> new Help());
        TrainView train = TrainAccess.get(p.level());
        int c = train == null ? -1 : TrainPhysics.ride(p).carriage;
        Vec3 at = c < 0 ? p.position() : train.pose(c).toLocal(p.position());
        AABB box = new AABB(at.x - 0.75, at.y - 0.05, at.z - 0.75, at.x + 0.75, at.y + 0.95, at.z + 0.75);
        if (h.carriage != c || h.interactable == null) {
            h.carriage = c;
            h.interactable = Interactable.custom(helpId(p), c, box)
                .prompt(() -> Component.translatable("interact.lasttrain.revive", p.getDisplayName()))
                .marker(true)
                .hold(Tuning.downed().reviveTicks())
                .refuseWhen(by -> by == p ? Component.translatable("message.lasttrain.downed") : null)
                .whileHolding((by, ticks) -> helping(p, by, ticks))
                .onUse(by -> finish(p, by));
            Interactions.register(h.interactable);
        } else {
            Interactions.move(helpId(p), box);
        }
        if (h.lastHeld >= 0 && p.server.getTickCount() - h.lastHeld > 2) {
            h.lastHeld = -100;
            h.interactable.hold(Tuning.downed().reviveTicks());
            p.setData(STATE, new State(true, 0, 0));
        }
    }

    private static void helping(ServerPlayer p, ServerPlayer by, int ticks) {
        Help h = HELP.get(p.getUUID());
        if (h == null) {
            return;
        }
        if (h.lastHeld < 0) {
            h.kit = kit(by) != null;
            h.interactable.hold(h.kit ? Tuning.downed().medicalKitTicks() : Tuning.downed().reviveTicks());
        }
        h.lastHeld = p.server.getTickCount();
        if (ticks % 3 == 0) {
            p.setData(STATE, new State(true, 0, Math.min(1, ticks / (float) (h.kit ? Tuning.downed().medicalKitTicks() : Tuning.downed().reviveTicks()))));
        }
    }

    private static void finish(ServerPlayer p, ServerPlayer by) {
        ItemStack kit = kit(by);
        if (kit != null) {
            kit.consume(1, by);
        }
        revive(p, by, kit != null);
    }

    @Nullable
    private static ItemStack kit(ServerPlayer by) {
        for (int i = 0; i < by.getInventory().getContainerSize(); i++) {
            ItemStack s = by.getInventory().getItem(i);
            if (s.getItem() instanceof MedicalKitItem) {
                return s;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ events

    @SubscribeEvent
    static void started(ServerStartedEvent event) {
        HELP.clear();
        WEAK.clear();
        allDown = 0;
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        HELP.clear();
        WEAK.clear();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !p.isCreative() && !p.isSpectator()) {
            event.setCanceled(true);
            down(p);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void hurt(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) {
            return;
        }
        if (isDown(p)) {
            event.setCanceled(true);
            return;
        }
        LivingEntity by = event.getSource().getEntity() instanceof LivingEntity l ? l : null;
        if (by instanceof Player && by != p) {
            float share = ServerSettings.friendlyFireDamage();
            if (share <= 0) {
                event.setCanceled(true);
                return;
            }
            event.setAmount(event.getAmount() * share);
        } else if (by != null && by != p && VestItem.isWorn(p)) {
            event.setAmount(event.getAmount() * (1 - Tuning.vest().biteReduction()));
        }
        if (isVulnerable(p)) {
            event.setAmount(event.getAmount() * Tuning.downed().vulnerableDamage());
        }
    }

    /** Creatures lose interest in someone who is already down. */
    @SubscribeEvent
    static void target(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof Player p && isDown(p)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
        int taking = 0;
        int down = 0;
        for (ServerPlayer p : List.copyOf(players)) {
            Integer weak = WEAK.get(p.getUUID());
            if (weak != null) {
                if (weak <= 1) {
                    WEAK.remove(p.getUUID());
                    p.setData(STATE, new State(isDown(p), 0, 0));
                    apply(p);
                } else {
                    WEAK.put(p.getUUID(), weak - 1);
                }
            }
            if (p.isSpectator() || p.isCreative()) {
                if (isDown(p)) {
                    standUp(p);
                }
                continue;
            }
            taking++;
            if (isDown(p)) {
                down++;
                offerHelp(p);
                p.setHealth(1);
                if (p.getY() < p.level().getMinBuildHeight() - 8) {
                    fetch(p);
                }
            }
        }
        if (taking > 0 && down == taking) {
            allDown++;
            if (allDown == Tuning.downed().wipeDelay()) {
                NeoForge.EVENT_BUS.post(new LastTrainEvent.TeamWiped(event.getServer().overworld()));
            } else if (allDown >= Tuning.downed().wipeDelay() + Tuning.downed().wipeFallback()) {
                LastTrain.LOG.warn("Nothing restored the wiped crew; getting everyone up");
                standUpAll(event.getServer());
            }
        } else {
            allDown = 0;
        }
    }

    /** Someone fell out of the world: back to the last carriage, or to the start when there is no train. */
    private static void fetch(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        TrainView train = TrainAccess.get(level);
        if (train != null) {
            TrainPhysics.place(p, 3, new Vec3(0, 1.3, -6), train.pose(3).yaw, 0);
        } else {
            BlockPos spawn = level.getSharedSpawnPos();
            p.teleportTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5);
        }
        p.resetFallDistance();
    }

    @SubscribeEvent
    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            State s = state(p);
            if (s.vulnerable > 0) {
                WEAK.put(p.getUUID(), s.vulnerable);
            }
            apply(p);
        }
    }

    @SubscribeEvent
    static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            dropHelp(p);
            Integer weak = WEAK.remove(p.getUUID());
            if (weak != null) {
                p.setData(STATE, new State(false, weak, 0)); // saved after this event
            }
        }
    }

    // ------------------------------------------------------------------ what a downed player cannot do

    @SubscribeEvent
    static void attack(AttackEntityEvent event) {
        event.setCanceled(event.isCanceled() || isDown(event.getEntity()));
    }

    @SubscribeEvent
    static void useItem(PlayerInteractEvent.RightClickItem event) {
        event.setCanceled(event.isCanceled() || isDown(event.getEntity()));
    }

    @SubscribeEvent
    static void useBlock(PlayerInteractEvent.RightClickBlock event) {
        event.setCanceled(event.isCanceled() || isDown(event.getEntity()));
    }

    @SubscribeEvent
    static void hitBlock(PlayerInteractEvent.LeftClickBlock event) {
        event.setCanceled(event.isCanceled() || isDown(event.getEntity()));
    }

    @SubscribeEvent
    static void useEntity(PlayerInteractEvent.EntityInteract event) {
        event.setCanceled(event.isCanceled() || isDown(event.getEntity()));
    }
}
