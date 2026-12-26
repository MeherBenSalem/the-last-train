package com.thelasttrain.creatures.boss.colossus;

import com.thelasttrain.core.Anchors;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Places on the line that start each phase, and the arches it tears down on the way. Measured at the locomotive's front. */
public record Marks(double phase2, double phase3, double tunnel, double door, List<Double> arches) {
    /** Phases that only start when something asks for them. */
    public static final Marks NONE = new Marks(Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE, List.of());

    public static Marks ofMap() {
        ColossusTuning.Marks m = ColossusTuning.GET.marks();
        return new Marks(Anchors.get(m.phase2()).s(), Anchors.get(m.phase3()).s(), Anchors.get(m.tunnel()).s(), Anchors.get(m.door()).s(), m.arches());
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putDouble("phase2", phase2);
        t.putDouble("phase3", phase3);
        t.putDouble("tunnel", tunnel);
        t.putDouble("door", door);
        ListTag l = new ListTag();
        arches.forEach(a -> l.add(DoubleTag.valueOf(a)));
        t.put("arches", l);
        return t;
    }

    static Marks load(CompoundTag t) {
        ListTag l = t.getList("arches", Tag.TAG_DOUBLE);
        return new Marks(t.getDouble("phase2"), t.getDouble("phase3"), t.getDouble("tunnel"), t.getDouble("door"),
            java.util.stream.IntStream.range(0, l.size()).mapToObj(l::getDouble).toList());
    }
}
