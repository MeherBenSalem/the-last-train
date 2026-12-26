package com.thelasttrain.mechanical;

import com.thelasttrain.mechanical.client.CarryRenderProvider;
import com.thelasttrain.mechanical.sim.Tuning;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/** A supply of the train crew with its own model. Heavy ones are carried in both hands and slow their bearer. */
public class HeavyItem extends Item implements GeoItem {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final String model;
    /** Key in {@code carry.weights}, or "" for something light. */
    private final String weight;
    private final String hint;

    public HeavyItem(Properties properties, String model, String weight, String hint) {
        super(properties);
        this.model = model;
        this.weight = weight;
        this.hint = hint;
    }

    /** Name of the geometry, texture and animation files. */
    public String model() {
        return model;
    }

    public boolean heavy() {
        return !weight.isEmpty();
    }

    /** True for things that need both hands. */
    public static boolean isHeavy(ItemStack stack) {
        return stack.getItem() instanceof HeavyItem h && h.heavy();
    }

    double weight(Tuning t) {
        return heavy() ? t.carry.weights.getOrDefault(weight, 1.0) : 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(hint).withStyle(ChatFormatting.GRAY));
        if (heavy()) {
            tooltip.add(Component.translatable("item.lasttrain.heavy").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new CarryRenderProvider());
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Pouring and carrying follow the bearer's work directly, see CarryItemRenderer; there is no clock to keep in step.
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
