package com.thelasttrain.creatures.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.creatures.Creature;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/** Files by species and look, plus the parts of the pose that depend on the moment: where it looks, and who has lost a hat. */
final class CreatureModel<T extends Creature> extends GeoModel<T> {
    private final float headTurn;

    /** @param headTurn how much of the look direction the head follows, 0..1; the rest is left to the animation */
    CreatureModel(float headTurn) {
        this.headTurn = headTurn;
    }

    private static String name(Creature c) {
        return c.look().isEmpty() ? c.species() : c.species() + "_" + c.look();
    }

    @Override
    public ResourceLocation getModelResource(T c) {
        return LastTrain.id("geo/entity/" + name(c) + ".geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(T c) {
        return LastTrain.id("textures/entity/" + name(c) + (c.frosted() ? "_frost.png" : ".png"));
    }

    @Override
    public ResourceLocation getAnimationResource(T c) {
        return LastTrain.id("animations/entity/" + c.species() + ".animation.json");
    }

    @Override
    public void setCustomAnimations(T c, long instance, AnimationState<T> state) {
        GeoBone extra = getAnimationProcessor().getBone("extra");
        if (extra != null) {
            extra.setHidden(c.seed() % 3 == 0);
        }
        GeoBone head = getAnimationProcessor().getBone("head");
        EntityModelData look = state.getData(DataTickets.ENTITY_MODEL_DATA);
        if (head != null && look != null && c.isAlive()) {
            // Every loop animates the head, so its rotation starts fresh each frame and this does not add up.
            float free = headTurn * (1 - c.cling(state.getPartialTick())) * (1 - c.dive(state.getPartialTick()));
            head.setRotY(head.getRotY() + Mth.clamp(look.netHeadYaw(), -65, 65) * free * Mth.DEG_TO_RAD);
            head.setRotX(head.getRotX() + Mth.clamp(look.headPitch(), -40, 40) * free * Mth.DEG_TO_RAD);
        }
    }
}
