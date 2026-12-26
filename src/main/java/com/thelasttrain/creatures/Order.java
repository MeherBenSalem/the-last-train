package com.thelasttrain.creatures;

import com.thelasttrain.creatures.train.Parts;
import java.util.List;

/**
 * What a creature was sent to do. It still defends itself and takes chances on the way.
 *
 * @param part for {@link Kind#PART}: "carriage/name"
 * @param zone Stalker: the anchor of the area it keeps to, or empty
 * @param retreat Stalker: anchors it withdraws to
 */
public record Order(Kind kind, String part, String zone, List<String> retreat) {
    public enum Kind {
        /** Go for the nearest player. */
        PLAYER,
        /** Get aboard the train, then go for whoever is there. */
        TRAIN,
        /** Break the named door or window, then come in. */
        PART,
        /** Stand and stare; harmless. */
        WATCH,
        /** Drop onto the passing train from above. */
        ROOF,
        /** Wait in ambush until somebody comes close. */
        HIDE,
        /** Stalker: be seen once, then slip away. */
        GLIMPSE,
        /** Stalker: the full hunt. */
        HUNT,
        /** Stalker: stops hiding and comes for whoever is off the train, with company or without. Still gives warning. */
        LUNGE,
        /** Drift about until something draws attention. */
        ROAM
    }

    public static final Order PLAYER = new Order(Kind.PLAYER, "");
    public static final Order ROAM = new Order(Kind.ROAM, "");

    public Order(Kind kind, String part) {
        this(kind, part, "", List.of());
    }

    /** Reads {@code behaviour} and {@code target} of a spawn_wave action. Without a behaviour the target alone decides. */
    static Order parse(String target, String behaviour, String zone, List<String> retreat) {
        Kind k = switch (behaviour) {
            case "", "hunt" -> null;
            case "chase" -> Kind.TRAIN;
            case "watch" -> Kind.WATCH;
            case "drop" -> Kind.ROOF;
            case "hide" -> Kind.HIDE;
            case "glimpse" -> Kind.GLIMPSE;
            case "prowl" -> Kind.HUNT;
            case "lunge" -> Kind.LUNGE;
            default -> throw new IllegalArgumentException("Unknown spawn_wave behaviour: " + behaviour);
        };
        return k == null ? parse(target) : new Order(k, "", zone, retreat);
    }

    /** Reads the {@code target} of a spawn_wave action: a kind in lower case, or a part such as "2/door_left". */
    public static Order parse(String target) {
        if (target.isEmpty()) {
            return PLAYER;
        }
        if (target.indexOf('/') > 0) {
            if (!Parts.valid(target)) {
                throw new IllegalArgumentException("spawn_wave target is not a door or window of the train: " + target);
            }
            return new Order(Kind.PART, target);
        }
        for (Kind k : Kind.values()) {
            if (k != Kind.PART && k.name().equalsIgnoreCase(target)) {
                return new Order(k, "");
            }
        }
        throw new IllegalArgumentException("Unknown spawn_wave target: " + target);
    }

    public boolean is(Kind k) {
        return kind == k;
    }
}
