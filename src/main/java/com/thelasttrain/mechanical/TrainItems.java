package com.thelasttrain.mechanical;

import com.thelasttrain.LastTrain;
import com.thelasttrain.mechanical.sim.Upgrades;
import com.thelasttrain.upgrades.UpgradeKitItem;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Everything the crew carries to the train. */
public final class TrainItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(LastTrain.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, LastTrain.MOD_ID);

    public static final DeferredItem<HeavyItem> FUEL_CANISTER = heavy("fuel_canister");
    public static final DeferredItem<HeavyItem> COOLANT_CANISTER = heavy("coolant_canister");
    public static final DeferredItem<HeavyItem> HEAVY_BATTERY = heavy("heavy_battery");
    public static final DeferredItem<RepairKitItem> REPAIR_KIT = ITEMS.register("repair_kit", () -> new RepairKitItem(new Item.Properties().stacksTo(4).fireResistant()));
    public static final DeferredItem<HeavyItem> SPARE_FUSE = ITEMS.register("spare_fuse",
        () -> new HeavyItem(new Item.Properties().stacksTo(8).fireResistant(), "spare_fuse", "", "item.lasttrain.spare_fuse.hint"));
    /** Upgrade kits by mount, for example "0/mount_engine". */
    public static final Map<String, DeferredItem<UpgradeKitItem>> UPGRADE_KITS = new LinkedHashMap<>();

    static {
        for (String mount : Upgrades.ALL) {
            UPGRADE_KITS.put(mount, ITEMS.register("upgrade_kit_" + Upgrades.name(mount), () -> new UpgradeKitItem(new Item.Properties().stacksTo(1).fireResistant(), mount)));
        }
        TABS.register("train_equipment", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.lasttrain.train_equipment"))
            .icon(() -> FUEL_CANISTER.get().getDefaultInstance())
            .displayItems((p, out) -> ITEMS.getEntries().forEach(i -> out.accept(i.get()))).build());
    }

    private TrainItems() {}

    private static DeferredItem<HeavyItem> heavy(String id) {
        return ITEMS.register(id, () -> new HeavyItem(new Item.Properties().stacksTo(1).fireResistant(), id, id, "item.lasttrain." + id + ".hint"));
    }

    static void init(IEventBus modBus) {
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}
