package com.thelasttrain.missions;

import com.thelasttrain.core.Anchors;
import com.thelasttrain.interaction.Interactable;
import com.thelasttrain.interaction.Interactions;
import com.thelasttrain.missions.engine.Chapter.Usable;
import com.thelasttrain.missions.engine.MissionMachine;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The consoles, levers and panels of the current chapter, as things players can look at and use. */
final class MissionWorld {
    private static final Set<String> REGISTERED = new HashSet<>();

    private MissionWorld() {}

    static void clear() {
        REGISTERED.forEach(Interactions::remove);
        REGISTERED.clear();
    }

    static void rebuild(Missions missions) {
        clear();
        MissionMachine machine = missions.machine();
        if (machine == null) {
            return;
        }
        for (Usable u : machine.chapter().usables()) {
            if (!Anchors.exists(u.anchor())) {
                continue; // the machine helps the crew past it
            }
            Interactable i = !u.side().isEmpty() ? Interactable.custom(u.key(), -1, half(u.anchor(), u.side()))
                : u.id().isEmpty() ? Interactable.anchor(u.anchor()) : Interactable.custom(u.key(), -1, whole(u.anchor()));
            Interactions.register(i.prompt(u.prompt()).hold((int) Math.round(u.hold() * 20))
                .enabledWhen(() -> missions.playing() && missions.machine() == machine && machine.usable(u))
                .refuseWhen(p -> u.needs() != null && !machine.test(u.needs()) ? Component.translatable(u.refusal()) : MissionItems.lacks(p, u))
                .onUse(p -> {
                    if (machine.usable(u) && MissionItems.lacks(p, u) == null) {
                        MissionItems.take(p, u.takes());
                        machine.use(u);
                    }
                }));
            REGISTERED.add(i.id());
        }
        missions.supplies().rebuild();
    }

    /** A console where several things are done one after the other. */
    private static AABB whole(String anchor) {
        Vec3 at = Anchors.get(anchor).pos();
        return new AABB(at.x - 1, at.y, at.z - 1, at.x + 1, at.y + 2, at.z + 1);
    }

    /** The left or right half of a console, as seen by somebody standing in front of it, on the side the anchor faces. */
    private static AABB half(String anchor, String side) {
        Anchors.Anchor a = Anchors.get(anchor);
        Vec3 left = Vec3.directionFromRotation(0, a.yaw() + 90);
        Vec3 at = a.pos().add(left.scale(side.equals("left") ? 0.55 : -0.55));
        return new AABB(at.x - 0.5, at.y, at.z - 0.5, at.x + 0.5, at.y + 2, at.z + 0.5);
    }
}
