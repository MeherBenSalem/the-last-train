package com.thelasttrain.combat;

import com.mojang.serialization.Codec;
import com.thelasttrain.LastTrain;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Everything this module registers. Item ids are the ones in docs/ASSETS.md section 3. */
public final class CombatItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(LastTrain.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, LastTrain.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, LastTrain.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, LastTrain.MOD_ID);

    /** Rounds in a weapon's magazine, or left in an opened ammunition pack. */
    public static final Supplier<DataComponentType<Integer>> ROUNDS =
        COMPONENTS.registerComponentType("rounds", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** Whether a flashlight is switched on. */
    public static final Supplier<DataComponentType<Boolean>> LIT =
        COMPONENTS.registerComponentType("lit", b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    public static final DeferredItem<MeleeWeapon> IMPROVISED_PIPE = item("improvised_pipe", MeleeWeapon::new, 1);
    public static final DeferredItem<MeleeWeapon> HEAVY_WRENCH = item("heavy_wrench", MeleeWeapon::new, 1);
    public static final DeferredItem<MeleeWeapon> CROWBAR = item("crowbar", MeleeWeapon::new, 1);

    public static final DeferredItem<Firearm> PISTOL = item("pistol", Firearm::new, 1);
    public static final DeferredItem<Firearm> SHOTGUN = item("shotgun", Firearm::new, 1);
    public static final DeferredItem<Firearm> ASSAULT_RIFLE = item("assault_rifle", Firearm::new, 1);

    public static final DeferredItem<AmmoItem> AMMO_PISTOL = item("ammo_pistol", AmmoItem::new, 16);
    public static final DeferredItem<AmmoItem> AMMO_SHOTGUN = item("ammo_shotgun", AmmoItem::new, 16);
    public static final DeferredItem<AmmoItem> AMMO_RIFLE = item("ammo_rifle", AmmoItem::new, 16);
    public static final DeferredItem<AmmoItem> AMMO_TURRET = item("ammo_turret", AmmoItem::new, 16);

    public static final DeferredItem<FlashlightItem> FLASHLIGHT = item("flashlight", FlashlightItem::new, 1);
    public static final DeferredItem<RadioItem> HANDHELD_RADIO = item("handheld_radio", RadioItem::new, 1);
    public static final DeferredItem<MedicalKitItem> MEDICAL_KIT = item("medical_kit", MedicalKitItem::new, 8);
    public static final DeferredItem<FlareItem> EMERGENCY_FLARE = item("emergency_flare", FlareItem::new, 16);
    public static final DeferredItem<VestItem> TACTICAL_ARMOR_VEST = item("tactical_armor_vest", VestItem::new, 1);

    public static final Supplier<EntityType<FlareEntity>> FLARE_ENTITY = ENTITIES.register("emergency_flare", () ->
        EntityType.Builder.<FlareEntity>of(FlareEntity::new, MobCategory.MISC)
            .sized(0.25F, 0.25F).fireImmune().clientTrackingRange(8).updateInterval(2).build("emergency_flare"));

    static {
        TABS.register("equipment", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.lasttrain.equipment"))
            .icon(() -> new ItemStack(ASSAULT_RIFLE.get()))
            .displayItems((params, out) -> all().forEach(i -> out.accept(i.get().getDefaultInstance())))
            .build());
    }

    private CombatItems() {}

    private static <T extends Item> DeferredItem<T> item(String id, Function<Item.Properties, T> make, int stack) {
        return ITEMS.registerItem(id, make, new Item.Properties().stacksTo(stack));
    }

    /** All items of this module. */
    public static List<DeferredItem<? extends Item>> all() {
        return List.of(IMPROVISED_PIPE, HEAVY_WRENCH, CROWBAR, PISTOL, SHOTGUN, ASSAULT_RIFLE, AMMO_PISTOL, AMMO_SHOTGUN, AMMO_RIFLE, AMMO_TURRET,
            FLASHLIGHT, HANDHELD_RADIO, MEDICAL_KIT, EMERGENCY_FLARE, TACTICAL_ARMOR_VEST);
    }

    static void init(IEventBus modBus) {
        ITEMS.register(modBus);
        COMPONENTS.register(modBus);
        ENTITIES.register(modBus);
        TABS.register(modBus);
    }
}
