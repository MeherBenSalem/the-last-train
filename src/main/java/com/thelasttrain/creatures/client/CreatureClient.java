package com.thelasttrain.creatures.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.creatures.Creature;
import com.thelasttrain.creatures.CreaturesModule;
import com.thelasttrain.physics.TrainPhysics;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Renderers, and the sounds and dust that belong to single frames of an animation. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class CreatureClient {
    private CreatureClient() {}

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CreaturesModule.INFECTED.get(), c -> new CreatureRenderer<>(c, 0.45F, 0.75F));
        event.registerEntityRenderer(CreaturesModule.RUNNER.get(), c -> new CreatureRenderer<>(c, 0.45F, 0.6F));
        event.registerEntityRenderer(CreaturesModule.CRAWLER.get(), c -> new CreatureRenderer<>(c, 0.6F, 0.6F));
        event.registerEntityRenderer(CreaturesModule.STALKER.get(), c -> new CreatureRenderer<>(c, 0.4F, 0.9F));
    }

    @SubscribeEvent
    static void setup(FMLClientSetupEvent event) {
        Creature.clientBeats = CreatureClient::beat;
    }

    private static void beat(Creature c, String instructions) {
        if (Minecraft.getInstance().isPaused()) {
            return;
        }
        for (String beat : instructions.split(";")) {
            switch (beat.trim()) {
                case "step" -> {
                    step(c, 1, 1);
                    dust(c, c.shownSpeed() > 3.5 ? 5 : 1);
                }
                case "drag" -> step(c, 0.6F, 0.72F);
                case "grab" -> sound(c, "train.hull_hit_light", 0.28F, 1.5F);
                case "tap" -> sound(c, "train.hull_hit_light", 0.4F, 2);
                case "scrape" -> {
                    step(c, 1.2F, 0.85F);
                    dust(c, 9);
                }
                case "land", "knees" -> {
                    step(c, 1.4F, 0.7F);
                    dust(c, 6);
                }
                case "fall" -> {
                    step(c, 1.8F, 0.5F);
                    dust(c, 12);
                }
                default -> { } // the server answers the others
            }
        }
    }

    private static void step(Creature c, float volume, float pitch) {
        float own = switch (c.species()) {
            case "runner" -> 0.55F;
            case "stalker" -> 0.3F;
            case "crawler" -> 0.4F;
            default -> 0.38F;
        };
        sound(c, c.species() + ".step", own * volume, pitch);
    }

    private static void sound(Creature c, String id, float volume, float pitch) {
        if (LTSounds.exists(id)) {
            c.level().playLocalSound(c.getX(), c.getY(), c.getZ(), LTSounds.get(id), SoundSource.HOSTILE, volume, pitch * (0.93F + c.getRandom().nextFloat() * 0.14F), false);
        }
    }

    /** Bits of the ground, thrown up behind. None on the train. */
    private static void dust(Creature c, int count) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (TrainPhysics.ride(c).carriage >= 0 || eye.distanceToSqr(c.position()) > 40 * 40) {
            return;
        }
        BlockState ground = c.level().getBlockState(BlockPos.containing(c.getX(), c.getY() - 0.2, c.getZ()));
        if (ground.getRenderShape() == RenderShape.INVISIBLE) {
            return;
        }
        RandomSource r = c.getRandom();
        Vec3 back = c.getDeltaMovement().multiply(-0.4, 0, -0.4);
        int n = Math.round(count * ClientSettings.particleDensity() + r.nextFloat() - 0.5F);
        for (int i = 0; i < n; i++) {
            c.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), c.getX() + r.nextGaussian() * 0.2, c.getY() + 0.05, c.getZ() + r.nextGaussian() * 0.2,
                back.x + r.nextGaussian() * 0.05, 0.12 + r.nextFloat() * 0.12, back.z + r.nextGaussian() * 0.05);
        }
    }
}
