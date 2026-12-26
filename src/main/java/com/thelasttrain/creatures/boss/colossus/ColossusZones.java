package com.thelasttrain.creatures.boss.colossus;

import com.thelasttrain.combat.HitZones.Zone;
import com.thelasttrain.creatures.boss.rig.Pose;
import com.thelasttrain.creatures.boss.rig.Skeleton;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Where shots land on the Colossus: its growths, and the hide that stops bullets. */
final class ColossusZones {
    private static final Skeleton S = Skeleton.COLOSSUS;

    /** Bones that stop bullets, with the half size of a box round points along them, in blocks. */
    record Hide(int bone, float[] at, float half) {}

    static final List<Hide> HIDE = List.of(
        hide("hips", 1.3F, 0, 124, 6), hide("abdomen", 1.0F, 0, 150, 10), hide("chest", 1.7F, 0, 186, 14), hide("chest", 1.5F, 18, 200, 14), hide("chest", 1.4F, -18, 198, 12),
        hide("head", 0.9F, -4, 204, -48), hide("arm_l1", 1.0F, 52, 180, 4), hide("arm_l1", 0.8F, 50, 158, 4), hide("arm_l2", 1.0F, 56, 122, 6), hide("arm_l2", 0.9F, 54, 96, 4),
        hide("hand_l", 0.95F, 50, 70, 0), hide("arm_r1", 0.6F, -42, 180, 0), hide("arm_r1", 0.55F, -42, 160, 0), hide("arm_r2", 0.5F, -42, 128, 0), hide("arm_r3", 0.5F, -42, 86, 0),
        hide("leg_l1", 0.9F, 20, 106, 7), hide("leg_l1", 0.75F, 20, 84, 7), hide("leg_l2", 0.65F, 20, 60, 8), hide("leg_l2", 0.5F, 20, 38, 8), hide("leg_l3", 0.5F, 20, 14, 6),
        hide("leg_r1", 0.85F, -20, 106, 7), hide("leg_r1", 0.7F, -20, 84, 7), hide("leg_r2", 0.6F, -20, 60, 8), hide("leg_r2", 0.5F, -20, 38, 8), hide("leg_r3", 0.5F, -20, 14, 6));

    private static Hide hide(String bone, float half, float... file) {
        return new Hide(S.bone(bone), new float[] {-file[0], file[1], file[2]}, half);
    }

    /**
     * What carries an open growth does not shield it. The arm that holds the train points straight at the crew, so its hand is always in front
     * of the growth: there the whole lower arm counts. Shots at the trunk hurt the chest a little, because it shows only from the front.
     */
    private static final Set<Integer> ARM = Set.of(S.bone("arm_l2"), S.bone("hand_l"));
    private static final Set<Integer> TRUNK = Set.of(S.bone("chest"), S.bone("abdomen"), S.bone("hips"));

    private ColossusZones() {}

    static List<Zone> of(Pose p, ColossusState state) {
        List<Zone> out = new ArrayList<>(HIDE.size() + 4);
        for (WeakPoint w : WeakPoint.values()) {
            if (!state.burst(w) && !(w == WeakPoint.FOREARM && state.mode == ColossusState.Mode.SEVERED)) {
                out.add(new Zone(w.id, box(p.place(w.bone), ColossusTuning.GET.weakRadius().of(w)), state.open(w) ? 1 : ColossusTuning.GET.closedShare()));
            }
        }
        for (Hide h : HIDE) {
            AABB box = box(p.place(h.bone, new Vector3f(h.at)), h.half);
            if (ARM.contains(h.bone) && state.open(WeakPoint.FOREARM)) {
                out.add(new Zone(WeakPoint.FOREARM.id, box, 1));
            } else if (TRUNK.contains(h.bone) && state.open(WeakPoint.CHEST)) {
                out.add(new Zone(WeakPoint.CHEST.id, box, ColossusTuning.GET.closedShare()));
            } else {
                out.add(new Zone("hide", box, 0));
            }
        }
        return out;
    }

    /** Model units to a box in the frame that {@link com.thelasttrain.combat.HitZones} uses: +Z ahead, +X left. */
    static AABB box(Vector3f m, double half) {
        Vec3 c = new Vec3(-m.x / 16, m.y / 16, -m.z / 16);
        return AABB.ofSize(c, half * 2, half * 2, half * 2);
    }
}
