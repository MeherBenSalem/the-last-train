package com.thelasttrain.rendering.fx.client;

/** An effect that lasts. */
public interface Effect {
    /** Once per game tick; false ends it. */
    boolean tick();

    /** Once per frame: submit lights to {@link SceneLights} and geometry to the batch. */
    default void collect(FxBatch out, FxFrame frame) {}
}
