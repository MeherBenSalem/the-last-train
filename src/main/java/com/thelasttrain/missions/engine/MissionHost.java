package com.thelasttrain.missions.engine;

import com.google.gson.JsonObject;
import com.thelasttrain.missions.engine.Chapter.Call;
import com.thelasttrain.missions.engine.Chapter.Need;
import javax.annotation.Nullable;

/** The world as the mission engine sees it. The game implements it on the server; the chapter simulator implements it without a game. */
public interface MissionHost {
    /** Carries out an action. Must not throw: one failing effect never stops a chapter. */
    void action(Call call);

    /** Answers a condition the engine does not know itself. An unknown one is false. */
    boolean condition(String id, JsonObject params);

    float trainValue(String key);

    /** Standing players within {@code radius} blocks of an anchor. */
    int playersNear(String anchor, double radius);

    /** False when nobody could ever stand at this map anchor, because it does not exist or the map has nothing there. */
    boolean built(String anchor);

    /** False when the map says from the start that it has no such place. Then the chapter goes on as if it did not exist. */
    boolean placed(String anchor);

    /** Puts what the crew lacks of a needed item into the train. False when they have it already. */
    boolean provide(Need need, int count);

    /** The engine has done a console's work itself, because the crew cannot get there or is stuck. */
    void solved(String anchor);

    void objectiveStarted(String objective);

    void objectiveCompleted(String objective);

    void choiceMade(String choice, String option);

    /** The big sequence in progress has changed. Null means calm. */
    void sequenceChanged(@Nullable String from, @Nullable String to);

    void chapterFinished();
}
