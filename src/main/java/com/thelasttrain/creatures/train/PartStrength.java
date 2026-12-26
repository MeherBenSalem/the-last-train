package com.thelasttrain.creatures.train;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.mechanical.TrainSystems;
import com.thelasttrain.train.Train;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Blows on doors and windows. Every blow is posted as {@link LastTrainEvent.TrainDamaged}; the mechanical module decides when a part gives
 * way and makes the sounds. On trains it does not run, such as those of the test lines, a part opens here once the blows add up to 1.
 */
public final class PartStrength {
    private static final Map<String, Float> DAMAGE = new HashMap<>();

    private PartStrength() {}

    public static void reset() {
        DAMAGE.clear();
    }

    /** Returns true when this blow opened the part. */
    public static boolean strike(ServerLevel level, Train train, String part, float amount, String cause) {
        if (Parts.open(train, part)) {
            return false;
        }
        NeoForge.EVENT_BUS.post(new LastTrainEvent.TrainDamaged(level, part, amount, cause));
        if (TrainSystems.get(level).active()) {
            return Parts.open(train, part);
        }
        if (!Parts.open(train, part)) {
            float total = Mth.clamp(DAMAGE.merge(part, amount, Float::sum), 0, 1);
            if (total >= 1) {
                DAMAGE.remove(part);
                train.setOpen(Parts.carriage(part), Parts.name(part), true);
                LastTrain.LOG.debug("{} broke {}", cause, part);
            }
        }
        boolean broken = Parts.open(train, part);
        boolean window = Parts.window(part);
        LTSounds.playOnTrain(level, broken ? window ? "train.window_break" : "train.door_break" : window ? "train.hull_hit_light" : "train.door_bash",
            Parts.carriage(part), Parts.centre(part), broken ? 1.6F : 1.1F, 0.9F + level.random.nextFloat() * 0.2F);
        return broken;
    }
}
