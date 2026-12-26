package com.thelasttrain.missions.engine;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;

/**
 * One chapter file, read and checked. The format is described in {@link ChapterParser}.
 *
 * @param onLoad runs whenever the chapter begins, by playing on or by a retake: gates, weather, supplies
 * @param onFinish runs when the last step is complete, before the next chapter loads
 */
public record Chapter(int number, String title, String subtitle, Retake retake, List<Call> onLoad, List<Call> onFinish, List<Usable> usables,
                      List<Supply> supplies, Map<String, Objective> objectives, List<Step> steps, List<Trigger> triggers, List<Choice> choices) {
    /** Something to do. {@code params} is the whole JSON object, so an action finds its own parameters in it. */
    public record Call(String id, JsonObject params, double delay, @Nullable Cond onlyIf) {}

    /** A question. {@code children} is filled for all_of, any_of and not. */
    public record Cond(String id, JsonObject params, List<Cond> children) {}

    /**
     * How far along an objective is. Exactly one form is used: a synced train value between {@code from} and {@code to}, the number of
     * conditions that hold, or the seconds a machine has been running.
     */
    public record Progress(int goal, @Nullable String value, double from, double to, List<Cond> count, @Nullable String running) {}

    /**
     * An item the crew cannot do without.
     *
     * @param source the supply station that hands out a replacement
     * @param key true for mission items, replaced after seconds; false for ordinary supplies, replaced after the director's patience
     * @param when the need exists only while this holds
     */
    public record Need(String item, int count, String source, boolean key, @Nullable Cond when) {}

    /** Listens for {@code done} from the moment the chapter loads, whether or not its step has begun. */
    public record Objective(String id, String text, boolean optional, Cond done, @Nullable Cond show, @Nullable Progress progress,
                            List<String> markers, List<Need> needs, List<Call> onDone) {}

    /** @param finish true when the step then counts as complete, so that nobody is ever stuck in it */
    public record Timeout(double after, double repeat, boolean finish, List<Call> run) {}

    /**
     * Steps are played in order. A step is complete when its required objectives are done and {@code until} holds. A step that is already
     * complete when it begins is passed silently: {@code onStart} (briefing, pressure) is left out, {@code onComplete} (consequences) still runs.
     *
     * @param also objectives that are on screen during the step without holding it up
     */
    public record Step(String id, List<String> objectives, List<String> also, @Nullable Cond until, List<Call> onStart, List<Call> onComplete, List<Timeout> timeouts) {}

    /** Fires once. @param calm waits, for a limited time, until no other big sequence is running */
    public record Trigger(String id, Cond when, boolean calm, List<Call> run) {}

    /** The first option whose condition holds is the crew's decision; it cannot be changed afterwards. */
    public record Choice(String id, List<Option> options) {}

    public record Option(String id, Cond when, List<Call> run) {}

    /**
     * Something at a map anchor that players press or hold.
     *
     * @param id tells apart several at one anchor; empty when it is the only one
     * @param side "left" or "right" half of the anchor, or empty for all of it
     * @param hold seconds the key is held
     * @param runs seconds the machine then works by itself
     * @param guard blocks within which somebody has to stay while it runs; 0 when nobody has to
     * @param tool item the player must carry and keeps; empty when bare hands will do
     * @param takes items that are used up, from the pockets of the player who does it
     */
    public record Usable(String anchor, String id, String side, String prompt, double hold, double runs, double guard, String tool,
                         Map<String, Integer> takes, @Nullable Cond when, @Nullable Cond needs, String refusal, List<Call> onStart, List<Call> onDone) {
        public String key() {
            return id.isEmpty() ? anchor : anchor + "#" + id;
        }

        /** True for the next thing to do at a console rather than another choice: its "when" asks for something done at the same anchor. */
        public boolean follows() {
            return when != null && when.id().equals("interact_done") && when.params().has("id") && anchor.equals(when.params().get("anchor").getAsString());
        }
    }

    /** A crate. @param open null when it was never locked */
    public record Supply(String at, Map<String, Integer> items, @Nullable Cond open, String refusal) {}

    /**
     * What a team has when it reaches this chapter, for starting here directly.
     *
     * @param each items every player gets
     * @param once items handed out one at a time among the players
     */
    public record Retake(double s, double speed, @Nullable String spawn, List<Call> train, Map<String, Integer> each, Map<String, Integer> once,
                         Map<String, Integer> locker) {}
}
