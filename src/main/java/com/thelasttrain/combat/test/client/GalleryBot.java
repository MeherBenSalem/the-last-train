package com.thelasttrain.combat.test.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.Equipment;
import com.thelasttrain.combat.Firearm;
import com.thelasttrain.combat.MeleeWeapon;
import com.thelasttrain.combat.client.WeaponInput;
import com.thelasttrain.combat.net.InputPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Client half of the gallery: uses whatever it is handed, on a fixed schedule. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class GalleryBot {
    private static final boolean ON = BotHands.ROLE.equals("armory") || BotHands.ROLE.equals("poser");
    private static Item held;
    private static int t;
    private static String prefix = "";

    private GalleryBot() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!ON || p == null) {
            return;
        }
        Item now = p.getMainHandItem().getItem();
        if (now != held) {
            held = now;
            t = 0;
            BotHands.use(false);
        }
        t++;
        if (!(now instanceof Equipment item)) {
            return;
        }
        String id = item.id();
        prefix = p.clientLevel.getDayTime() % 24000 > 13000 ? "night_" : "";
        if (t == 20) {
            shoot(id + "_1_idle");
        }
        if (now instanceof Firearm f) {
            if (t == 22) {
                BotHands.use(true);
            }
            if (t == 36) {
                shoot(id + "_2_aim");
                WeaponInput.pull();
            }
            if (t == 37) {
                shoot(id + "_3_fire");
            }
            if (t == 38) {
                BotHands.use(false);
                shoot(id + "_4_kick");
            }
            if (t == 46) {
                shoot(id + "_5_after");
            }
            if (t == 62) {
                WeaponInput.pull(); // from the hip
            }
            if (t == 63) {
                shoot(id + "_6_hipfire");
            }
            if (t == 82) {
                WeaponInput.reloadNow();
            }
            if (t == 90 || t == 98 || t == 106 || t == 114 || t == 122 && id.equals("shotgun")) {
                shoot(id + "_7_reload" + t);
            }
        } else if (now instanceof MeleeWeapon m) {
            if (t == 24) {
                WeaponInput.pull();
            }
            int into = t - 25;
            if (into == 1 || into == m.stats().windup() - 1 || into == m.stats().windup() + 1 || into == m.stats().windup() + 4) {
                shoot(id + "_2_swing" + into);
            }
        } else if (t == 24) {
            if (id.equals("flashlight")) {
                PacketDistributor.sendToServer(new InputPayload(InputPayload.Input.FLASHLIGHT, 1));
            } else {
                BotHands.use(true);
                mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
            }
        } else if (t == 32 || t == 40 || t == 50) {
            shoot(id + "_2_use" + t);
        } else if (t == 54) {
            BotHands.use(false);
        }
    }

    private static void shoot(String name) {
        if (BotHands.ROLE.equals("armory")) {
            BotHands.picture(prefix + name);
        }
    }
}
