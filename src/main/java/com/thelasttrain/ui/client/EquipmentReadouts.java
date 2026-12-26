package com.thelasttrain.ui.client;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import javax.annotation.Nullable;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * What the HUD shows about the item in hand. The module that owns an item registers a provider from its client set-up; it is asked every
 * frame while the item is held, so it should only read values.
 *
 * <pre>EquipmentReadouts.register((stack, player) -> stack.getItem() instanceof Firearm f ? Readout.ammo(f.loaded(stack), f.size(), f.reserve(player)) : null);</pre>
 */
public final class EquipmentReadouts {
    /**
     * @param main the large number, such as rounds loaded, or "" for none
     * @param side the small one, such as rounds in reserve, or ""
     * @param level a bar from 0 to 1 (battery, heat, reload), or -1 for none
     * @param warning draws attention: empty magazine, overheating, low battery
     * @param note a short state such as "Reloading", or null
     */
    public record Readout(String main, String side, float level, boolean warning, @Nullable Component note) {
        public static Readout ammo(int loaded, int magazine, int reserve) {
            return new Readout(Integer.toString(loaded), Integer.toString(reserve), -1, loaded * 4 <= magazine, null);
        }

        public static Readout level(float level, boolean warning) {
            return new Readout("", "", level, warning, null);
        }
    }

    private static final List<BiFunction<ItemStack, LocalPlayer, Readout>> PROVIDERS = new CopyOnWriteArrayList<>();

    private EquipmentReadouts() {}

    /** The provider returns null for items it does not know. */
    public static void register(BiFunction<ItemStack, LocalPlayer, Readout> provider) {
        PROVIDERS.add(provider);
    }

    @Nullable
    static Readout of(ItemStack stack, LocalPlayer player) {
        for (var p : PROVIDERS) {
            Readout r = p.apply(stack, player);
            if (r != null) {
                return r;
            }
        }
        return null;
    }
}
