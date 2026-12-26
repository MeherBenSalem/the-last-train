package com.thelasttrain.narrative;

import com.thelasttrain.LastTrain;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javax.annotation.Nullable;

/**
 * Sends one transmission at a time. Reminders (ids that begin with "any_" and lines ending in "_hint") are dropped rather than queued behind the
 * story, and a line that has waited too long is dropped too, because by then the crew is somewhere else.
 */
public final class RadioQueue {
    private static final int GAP = 12;
    private static final int PATIENCE = 45 * 20;

    private record Waiting(RadioLine line, long since) {}

    private final Consumer<RadioPayload> sender;
    private final List<Waiting> queue = new ArrayList<>();
    private final Set<String> played = new HashSet<>();
    private final Set<String> unknown = new HashSet<>();
    private long now;
    private long busyUntil;
    @Nullable
    private RadioLine current;

    public RadioQueue(Consumer<RadioPayload> sender) {
        this.sender = sender;
    }

    private static boolean reminder(RadioLine line) {
        return line.id().startsWith("any_") || line.id().endsWith("_hint");
    }

    /** @param repeat whether the line may be heard more than once in an adventure. Returns false when it will not be played. */
    public boolean play(String id, boolean repeat) {
        RadioLine line = RadioLines.find(id);
        if (line == null) {
            if (unknown.add(id)) {
                LastTrain.LOG.warn("There is no radio line {}", id);
            }
            return false;
        }
        boolean waiting = queue.stream().anyMatch(w -> w.line.equals(line));
        if (waiting || line.equals(current) || !repeat && played.contains(line.id())) {
            return false;
        }
        if (reminder(line) && (current != null || !queue.isEmpty())) {
            return false;
        }
        played.add(line.id());
        queue.add(new Waiting(line, now));
        return true;
    }

    /** Once per game tick. */
    public void tick() {
        now++;
        if (now < busyUntil) {
            return;
        }
        current = null;
        queue.removeIf(w -> now - w.since > PATIENCE);
        if (!queue.isEmpty()) {
            current = queue.removeFirst().line;
            int ticks = RadioLines.ticks(current);
            busyUntil = now + ticks + GAP;
            sender.accept(new RadioPayload(current.id(), ticks));
        }
    }

    public boolean busy() {
        return current != null || !queue.isEmpty();
    }

    /** Silence, for a restore. What has been heard is replaced by {@code heard}, so that lines after the checkpoint are heard again. */
    public void reset(Set<String> heard) {
        queue.clear();
        played.clear();
        played.addAll(heard);
        if (current != null) {
            sender.accept(new RadioPayload("", 0));
        }
        current = null;
        busyUntil = 0;
    }

    public Set<String> heard() {
        return Set.copyOf(played);
    }
}
