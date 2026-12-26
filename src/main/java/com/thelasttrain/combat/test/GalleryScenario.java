package com.thelasttrain.combat.test;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.CombatItems;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.List;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Pictures of every item in both views: {@code play_test.py gallery --roles armory,poser}. Two players face each other and are handed one
 * item after the other; their clients use it through the ordinary controls and the first one takes screenshots. {@code
 * --jvm=-Dlasttrain.gallery=pistol,night/flashlight} chooses the items; those with {@code night/} are used inside the train in the dark.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class GalleryScenario {
    private static final boolean ON = "gallery".equals(System.getProperty("lasttrain.scenario"));
    private static final List<String> ITEMS = List.of(System.getProperty("lasttrain.gallery",
        "pistol,shotgun,assault_rifle,improvised_pipe,heavy_wrench,crowbar,flashlight,handheld_radio,medical_kit,emergency_flare,ammo_rifle,tactical_armor_vest,"
            + "night/flashlight,night/pistol,night/emergency_flare").split(","));
    private static boolean night;
    private static int clock = -1;
    private static int item = -1;
    private static int next;

    private GalleryScenario() {}

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (!ON) {
            return;
        }
        Attendance.check(event.getServer(), 2);
        ServerLevel level = event.getServer().overworld();
        List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
        if (clock < 0) {
            if (players.size() < 2 || players.stream().anyMatch(p -> p.tickCount < 60)) {
                return;
            }
            clock = 0;
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, event.getServer());
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, event.getServer());
            level.setDayTime(5000);
            for (ServerPlayer p : players) {
                boolean first = p.getScoreboardName().endsWith("1");
                p.setGameMode(GameType.SURVIVAL);
                p.teleportTo(level, first ? 200.5 : 201.3, -60, first ? 200.5 : 203.1, first ? 0 : 158, 0);
                for (Item ammo : new Item[] {CombatItems.AMMO_PISTOL.get(), CombatItems.AMMO_SHOTGUN.get(), CombatItems.AMMO_RIFLE.get()}) {
                    p.getInventory().add(new ItemStack(ammo, 8));
                }
                p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(CombatItems.TACTICAL_ARMOR_VEST.get()));
            }
            next = 40;
        }
        clock++;
        if (clock < next) {
            return;
        }
        item++;
        if (item >= ITEMS.size()) {
            LastTrain.LOG.info("SCENARIO finished");
            clock = Integer.MIN_VALUE / 2;
            event.getServer().halt(false);
            return;
        }
        String id = ITEMS.get(item);
        if (id.startsWith("night/")) {
            id = id.substring(6);
            if (!night) {
                night = true;
                item--;
                next = clock + 40;
                level.setDayTime(18000);
                Train t = TrainManager.get(level).create("proto", 80);
                for (ServerPlayer p : players) {
                    boolean first = p.getScoreboardName().endsWith("1");
                    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    TrainPhysics.place(p, 2, first ? new Vec3(-0.7, 1.3, 3.2) : new Vec3(0.2, 1.3, 0.4), t.pose(2).yaw + (first ? 180 : 0), 0);
                }
                return;
            }
        }
        String wanted = id;
        next = clock + (id.equals("shotgun") ? 190 : id.equals("pistol") || id.equals("assault_rifle") ? 130 : id.equals("emergency_flare") ? 75 : 62);
        for (ServerPlayer p : players) {
            ItemStack stack = new ItemStack(CombatItems.all().stream().filter(i -> i.getId().getPath().equals(wanted)).findFirst().orElseThrow().get());
            p.getInventory().selected = 4;
            p.connection.send(new ClientboundSetCarriedItemPacket(4));
            p.setHealth(id.equals("medical_kit") ? 8 : 20);
            p.setItemInHand(InteractionHand.MAIN_HAND, stack);
            p.setItemInHand(InteractionHand.OFF_HAND, id.equals("pistol") && night ? new ItemStack(CombatItems.FLASHLIGHT.get()) : ItemStack.EMPTY);
        }
    }
}
