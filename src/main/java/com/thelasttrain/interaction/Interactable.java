package com.thelasttrain.interaction;

import com.thelasttrain.core.Anchors;
import com.thelasttrain.train.CarriageDef;
import com.thelasttrain.train.TrainView;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Something a player can look at and use, on the train or in the world. All callbacks run on the server.
 *
 * <pre>
 * Interactions.register(Interactable.part("0/ignition").prompt("interact.lasttrain.ignition").hold(20).onUse(p -> ...));
 * Interactions.register(Interactable.anchor("depot.gate_control").prompt(...).hold(40).enabledWhen(() -> ...).onUse(p -> ...));
 * </pre>
 */
public final class Interactable {
    final String id;
    /** -1 for the world, otherwise the carriage whose axes the box uses. */
    final int carriage;
    AABB box;
    Supplier<Component> prompt = () -> Component.empty();
    int holdTicks;
    BooleanSupplier enabled = () -> true;
    Function<ServerPlayer, Component> refuse = p -> null;
    Consumer<ServerPlayer> use = p -> {};
    @Nullable
    BiConsumer<ServerPlayer, Integer> adjust;
    BiConsumer<ServerPlayer, Integer> holding = (p, t) -> {};
    boolean marker;

    private Interactable(String id, int carriage, AABB box) {
        this.id = id;
        this.carriage = carriage;
        this.box = box;
    }

    /** A named part of a carriage, "carriage/part". The box comes from the "parts" section of the carriage file. */
    public static Interactable part(String id) {
        int carriage = id.charAt(0) - '0';
        CarriageDef def = TrainView.defOf(carriage);
        var parts = def.raw.getAsJsonObject("parts");
        String name = id.substring(2);
        if (parts == null || !parts.has(name)) {
            throw new IllegalArgumentException("Carriage file " + def.id + " has no part " + name);
        }
        return new Interactable(id, carriage, CarriageDef.readBox(parts.getAsJsonArray(name)));
    }

    /** A map anchor. Points get a box 1.4 blocks wide and 2 high. */
    public static Interactable anchor(String name) {
        Anchors.Anchor a = Anchors.get(name);
        Vec3 p = a.pos();
        return new Interactable(name, -1, a.box() != null ? a.box() : new AABB(p.x - 0.7, p.y, p.z - 0.7, p.x + 0.7, p.y + 2, p.z + 0.7));
    }

    /** Anything else, such as a downed player. Change the box with {@link Interactions#move}. */
    public static Interactable custom(String id, int carriage, AABB box) {
        return new Interactable(id, carriage, box);
    }

    public Interactable prompt(String translationKey) {
        return prompt(() -> Component.translatable(translationKey));
    }

    public Interactable prompt(Supplier<Component> text) {
        prompt = text;
        return this;
    }

    /** Ticks the use key must be held. 0 acts at once. */
    public Interactable hold(int ticks) {
        holdTicks = ticks;
        return this;
    }

    public Interactable enabledWhen(BooleanSupplier condition) {
        enabled = condition;
        return this;
    }

    /** Returns the reason this player cannot use it now ("You need a spare fuse"), or null when they can. */
    public Interactable refuseWhen(Function<ServerPlayer, Component> reason) {
        refuse = reason;
        return this;
    }

    public Interactable onUse(Consumer<ServerPlayer> action) {
        use = action;
        return this;
    }

    /** Makes it a lever: the scroll wheel sends +1 or -1 while looking at it. */
    public Interactable onAdjust(BiConsumer<ServerPlayer, Integer> action) {
        adjust = action;
        return this;
    }

    /** Called every tick of a hold with the ticks held so far, for repair sounds, sparks and animation. */
    public Interactable whileHolding(BiConsumer<ServerPlayer, Integer> action) {
        holding = action;
        return this;
    }

    /** Shows an objective marker on it. */
    public Interactable marker(boolean on) {
        marker = on;
        return this;
    }

    public String id() {
        return id;
    }
}
