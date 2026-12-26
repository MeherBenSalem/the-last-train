package com.thelasttrain.combat.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.Ballistics;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.combat.Firearm;
import com.thelasttrain.combat.MeleeWeapon;
import com.thelasttrain.combat.ReloadClock;
import com.thelasttrain.combat.Tuning;
import com.thelasttrain.combat.net.InputPayload;
import com.thelasttrain.combat.net.ShotPayload;
import com.thelasttrain.combat.net.ShotResultPayload;
import com.thelasttrain.combat.net.ShotResultPayload.Outcome;
import com.thelasttrain.combat.net.StrikePayload;
import com.thelasttrain.interaction.client.ClientInteractions;
import com.thelasttrain.rendering.fx.client.CameraShake;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Trigger, sight, reload and swing. Everything is shown at once, by the same rules the server applies a moment later; the server's answer
 * corrects the number of rounds and confirms hits.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class WeaponInput {
    static final KeyMapping RELOAD = new KeyMapping("key.lasttrain.reload", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R,
        "key.categories.lasttrain");
    static final KeyMapping FLASHLIGHT = new KeyMapping("key.lasttrain.flashlight", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G,
        "key.categories.lasttrain");

    /** A click is remembered this long, so that one made just before the weapon is ready still counts. */
    private static final int PATIENCE = 4;

    private static int tick;
    private static float ready;
    private static int shot = RandomSource.create().nextInt(1 << 20);
    private static final Map<Integer, Integer> PENDING = new LinkedHashMap<>();
    /** Shots whose hit was already shown when they were fired, by the same calculation the server makes. */
    private static final Map<Integer, Outcome> FORESEEN = new LinkedHashMap<>();
    /** Shots by what this client showed and what the server answered: hit and hit, hit and miss, miss and hit, miss and miss. */
    private static final int[] AGREED = new int[4];
    private static int acknowledged;
    private static int answeredAt = -100;
    private static float bloom;
    private static int clicked = -100;
    private static boolean sightKey;
    private static boolean aiming;
    @Nullable
    private static ReloadClock reload;
    private static int reloadAt = -1;
    private static int strikeAt = -1;
    private static int swing;
    private static int slot = -1;
    private static Item held;
    private static int dryUntil;

    private WeaponInput() {}

    // ------------------------------------------------------------------ questions

    static boolean aiming() {
        return aiming;
    }

    static float bloom() {
        return bloom;
    }

    public static boolean reloading() {
        return reload != null;
    }

    /** 0 standing, about 0.6 walking, 1 running or in the air. */
    static float moving(LocalPlayer p) {
        if (!p.onGround()) {
            return 1;
        }
        double input = Math.min(1, Math.hypot(p.input.forwardImpulse, p.input.leftImpulse));
        return (float) input * (p.isSprinting() ? 1 : p.isCrouching() ? 0.3F : 0.6F);
    }

    /** Rounds in the weapon, counting shots the server has not answered yet. */
    public static int rounds() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !(p.getMainHandItem().getItem() instanceof Firearm gun)) {
            return 0;
        }
        int synced = gun.loaded(p.getMainHandItem());
        return PENDING.isEmpty() && tick - answeredAt > 3 ? synced : Math.max(0, acknowledged - PENDING.size());
    }

    // ------------------------------------------------------------------ keys

    @SubscribeEvent(priority = EventPriority.NORMAL)
    static void click(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) {
            return;
        }
        Item item = p.getMainHandItem().getItem();
        boolean weapon = item instanceof Firearm || item instanceof MeleeWeapon || TurretView.manning() || Downed.isDown(p);
        if (weapon && (event.isAttack() || event.isUseItem() && !(item instanceof MeleeWeapon))) {
            if (event.isAttack()) {
                clicked = tick;
            }
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    /** Pulls the trigger once. For automated clients, whose windows have no mouse. */
    public static void pull() {
        clicked = tick;
    }

    /** Presses the reload key once, for the same reason. */
    public static void reloadNow() {
        KeyMapping.click(RELOAD.getKey());
    }

    @SubscribeEvent
    static void move(MovementInputUpdateEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer p)) {
            return;
        }
        var in = event.getInput();
        if (Downed.isDown(p)) {
            in.jumping = false;
            p.setSprinting(false);
            return;
        }
        if (TurretView.manning()) {
            TurretView.stand(in);
            return;
        }
        if (p.getMainHandItem().getItem() instanceof Firearm f) {
            float k = aiming ? f.stats().aimSpeed() : f.stats().carrySpeed();
            in.forwardImpulse *= k;
            in.leftImpulse *= k;
            if (aiming) {
                p.setSprinting(false);
            }
        }
    }

    /** Aimed, the mouse moves the view as slowly as the magnified picture asks for. */
    @SubscribeEvent
    static void turn(CalculatePlayerTurnEvent event) {
        float aim = FirstPerson.aim();
        if (aim > 0 && Minecraft.getInstance().player != null && Minecraft.getInstance().player.getMainHandItem().getItem() instanceof Firearm f) {
            event.setMouseSensitivity(event.getMouseSensitivity() * (1 - f.stats().zoom() * 1.1 * aim));
        }
    }

    // ------------------------------------------------------------------ tick

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.isPaused()) {
            return;
        }
        tick++;
        ItemStack stack = p.getMainHandItem();
        if (slot != p.getInventory().selected || held != stack.getItem()) {
            slot = p.getInventory().selected;
            held = stack.getItem();
            putAway(p);
        }
        PENDING.values().removeIf(at -> tick - at > 60);
        boolean free = mc.screen == null && !p.isSpectator() && !Downed.isDown(p);
        boolean wantsReload = false;
        while (RELOAD.consumeClick()) {
            wantsReload = free;
        }
        while (FLASHLIGHT.consumeClick()) {
            if (free) {
                send(InputPayload.Input.FLASHLIGHT, 1);
            }
        }
        boolean trigger = free && mc.options.keyAttack.isDown();
        boolean click = free && tick - clicked <= PATIENCE;
        if (TurretView.manning()) {
            sight(p, false);
            TurretView.control(p, trigger || click, wantsReload);
            clicked = trigger ? clicked : -100;
            return;
        }
        if (!free) {
            reload = null;
            strikeAt = -1;
        }
        if (stack.getItem() instanceof Firearm gun) {
            gun(p, stack, gun, trigger, click, wantsReload, free);
        } else {
            sight(p, false);
            if (stack.getItem() instanceof MeleeWeapon weapon) {
                melee(p, weapon, trigger || click);
            }
        }
    }

    private static void putAway(LocalPlayer p) {
        if (reload != null || strikeAt >= 0) {
            HeldActions.start(p.getId(), "");
        }
        reload = null;
        reloadAt = -1;
        strikeAt = -1;
        bloom = 0;
        PENDING.clear();
        answeredAt = -100;
        ready = tick + 5;
        clicked = -100;
    }

    private static void send(InputPayload.Input input, int value) {
        PacketDistributor.sendToServer(new InputPayload(input, value));
    }

    // ------------------------------------------------------------------ guns

    private static void sight(LocalPlayer p, boolean on) {
        if (on != aiming) {
            aiming = on;
            HeldActions.aim(p.getId(), on);
            send(InputPayload.Input.AIM, on ? 1 : 0);
        }
    }

    private static void gun(LocalPlayer p, ItemStack stack, Firearm gun, boolean trigger, boolean click, boolean wantsReload, boolean free) {
        Tuning.Gun g = gun.stats();
        boolean key = free && Minecraft.getInstance().options.keyUse.isDown();
        sightKey = key && (sightKey || ClientInteractions.focused() == null);
        sight(p, sightKey && reload == null && !p.isUsingItem());
        bloom = Math.max(0, bloom - g.bloomRecovery());

        if (reload != null) {
            step(p);
        }
        int rounds = rounds();
        if ((wantsReload || reloadAt >= 0 && tick >= reloadAt && rounds == 0) && reload == null && tick >= ready) {
            reloadAt = -1;
            begin(p, stack, gun);
        }
        boolean pull = g.automatic() ? trigger || click : click;
        if (!pull || !free || p.isUsingItem()) {
            return;
        }
        if (reload != null && !(reload.oneByOne() && rounds > 0)) {
            return;
        }
        if (p.isSprinting()) {
            p.setSprinting(false); // the weapon comes up first; the click is remembered
        }
        if (tick < ready || !FirstPerson.ready()) {
            if (g.automatic() || click) {
                clicked = Math.max(clicked, tick - PATIENCE + 1);
            }
            return;
        }
        if (rounds <= 0) {
            clicked = -100;
            if (tick >= dryUntil) {
                dryUntil = tick + 8;
                Sfx.hands(p, "weapon.dry_fire", 0.6F, 1);
                if (gun.reserve(p) > 0 || p.hasInfiniteMaterials()) {
                    reloadAt = tick + 5;
                }
            }
            return;
        }
        reload = null;
        clicked = -100;
        ready = Math.max(ready, tick) + g.interval();
        fire(p, gun, g, rounds);
    }

    private static void fire(LocalPlayer p, Firearm gun, Tuning.Gun g, int rounds) {
        if (PENDING.isEmpty()) {
            acknowledged = rounds;
        }
        float spread = g.spread(FirstPerson.aim(), moving(p), bloom);
        Seen seen = Seen.of(p, p.getViewVector(1), g.range(), spread);
        PENDING.put(++shot, tick);
        PacketDistributor.sendToServer(new ShotPayload(shot, false, spread, seen.aimed()));
        List<Ballistics.End> ends = trace(p, seen, g.pellets(), spread, g.range(), g.headshot());
        ShotEffects.own(p, gun.id(), seen, ends);
        foresee(shot, ends);
        if (rounds == 1) {
            Sfx.later(1, () -> Sfx.hands(p, "weapon.dry_fire", 0.45F, 1.25F)); // the action stays open on the last round
        }
        bloom = Math.min(g.bloomMax(), bloom + g.bloom());
        HeldActions.start(p.getId(), "fire");
        FirstPerson.recoil(g);
        Recoil.kick(g.recoilPitch(), g.recoilYaw(), g.recoilReturn(), FirstPerson.aim());
    }

    /** The hit marker belongs to the shot, not to the server's answer a moment later. */
    static void foresee(int number, List<Ballistics.End> ends) {
        Outcome best = Outcome.MISSED;
        for (Ballistics.End e : ends) {
            if (e.struck() != null && e.struck().damage() > 0) {
                Outcome o = e.struck().damage() > 1 ? Outcome.HEAD : Outcome.HIT;
                best = o.compareTo(best) > 0 ? o : best;
            }
        }
        if (best != Outcome.MISSED) {
            FORESEEN.put(number, best);
            HitMarker.show(best);
        }
        while (FORESEEN.size() > 40) {
            FORESEEN.remove(FORESEEN.keySet().iterator().next());
        }
    }

    /** How often the foreseen hits were right, since the last call. */
    public static String agreement() {
        String s = "client and server: %d hits agreed, %d shown but refused, %d not foreseen, %d misses agreed".formatted(AGREED[0], AGREED[1], AGREED[2], AGREED[3]);
        Arrays.fill(AGREED, 0);
        return s;
    }

    /** True while the magazine is empty and the hands are not refilling it. */
    static boolean empty() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && p.getMainHandItem().getItem() instanceof Firearm && reload == null && rounds() == 0;
    }

    static int nextShot() {
        return ++shot;
    }

    static List<Ballistics.End> trace(LocalPlayer p, Seen seen, int pellets, float spread, float range, float headshot) {
        RandomSource random = Ballistics.random(p.getUUID(), shot);
        List<Ballistics.End> ends = new ArrayList<>();
        for (int i = 0; i < pellets; i++) {
            ends.add(Ballistics.trace(p.level(), seen.train(), seen.poses(), seen.from(), Ballistics.deviate(seen.dir(), spread, random), range,
                seen.targets(), headshot));
        }
        return ends;
    }

    // ------------------------------------------------------------------ reload

    private static void begin(LocalPlayer p, ItemStack stack, Firearm gun) {
        int loaded = gun.loaded(stack);
        int missing = gun.stats().magazine() - loaded;
        int have = p.hasInfiniteMaterials() ? missing : gun.reserve(p);
        if (missing <= 0 || have <= 0 || !PENDING.isEmpty()) {
            return;
        }
        reload = new ReloadClock(gun.stats(), loaded == 0, Math.min(missing, have));
        send(InputPayload.Input.RELOAD, 1);
        act(p, "reload");
    }

    private static void step(LocalPlayer p) {
        switch (reload.advance()) {
            case SHELL -> act(p, "shell");
            case CLOSE -> act(p, reload.empty ? "pump" : "close");
            case DONE -> reload = null;
            case INSERT, NONE -> { }
        }
    }

    private static void act(LocalPlayer p, String action) {
        HeldActions.start(p.getId(), action);
        Sfx.action(p, action);
    }

    // ------------------------------------------------------------------ melee

    private static void melee(LocalPlayer p, MeleeWeapon weapon, boolean attack) {
        Tuning.Melee m = weapon.stats();
        if (strikeAt >= 0 && tick >= strikeAt) {
            strikeAt = -1;
            Seen seen = Seen.of(p, p.getViewVector(1), m.reach() + 1, m.arc());
            PacketDistributor.sendToServer(new StrikePayload(swing, seen.aimed()));
        }
        if (attack && tick >= ready && FirstPerson.ready() && !p.isUsingItem()) {
            clicked = -100;
            swing = swing + 1 & 0xFFFF;
            ready = tick + m.recovery();
            strikeAt = tick + m.windup();
            send(InputPayload.Input.SWING, swing);
            act(p, swing % 2 == 0 ? "swing_a" : "swing_b");
        }
    }

    // ------------------------------------------------------------------ answers

    static void result(ShotResultPayload r) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) {
            return;
        }
        boolean gunshot = PENDING.remove(r.shot()) != null;
        if (gunshot && r.rounds() >= 0) {
            acknowledged = r.rounds();
            answeredAt = tick;
        }
        if (r.rounds() < 0 && r.outcome().compareTo(Outcome.STOPPED) >= 0) {
            FirstPerson.jolt(r.outcome() == Outcome.STOPPED ? 1.6F : 1);
            CameraShake.add(r.outcome() == Outcome.STOPPED ? 0.12F : 0.18F, 4);
        }
        Outcome shown = FORESEEN.remove(r.shot());
        boolean hit = r.outcome().compareTo(Outcome.HIT) >= 0;
        AGREED[shown == null ? hit ? 2 : 3 : hit ? 0 : 1]++;
        if (hit && (shown == null || r.outcome() == Outcome.KILLED)) {
            HitMarker.show(r.outcome());
        }
    }

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        PENDING.clear();
        FORESEEN.clear();
        reload = null;
        aiming = false;
        strikeAt = -1;
        held = null;
        slot = -1;
    }
}
