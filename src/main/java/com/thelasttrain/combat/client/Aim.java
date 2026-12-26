package com.thelasttrain.combat.client;

import com.thelasttrain.combat.Firearm;
import com.thelasttrain.combat.Tuning;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/** What a crosshair needs to know about the weapon in hand. */
public final class Aim {
    private Aim() {}

    /** Half-angle in degrees within which the next shot may land, or 0 without a gun. */
    public static float spread() {
        if (TurretView.manning()) {
            return Tuning.turret().spread();
        }
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && p.getMainHandItem().getItem() instanceof Firearm f
            ? f.stats().spread(FirstPerson.aim(), WeaponInput.moving(p), WeaponInput.bloom()) : 0;
    }

    /** The same as a share of the picture's height, from its middle. */
    public static float spreadOnScreen() {
        return (float) (Math.tan(Math.toRadians(spread())) / Math.tan(Math.toRadians(FirstPerson.worldFov() / 2)) / 2);
    }

    /** 0 from the hip to 1 with the sight in front of the eye. */
    public static float aiming() {
        return FirstPerson.aim();
    }

    /** True while the weapon's own sight, or the turret's, marks the point of impact. */
    public static boolean hideCrosshair() {
        return TurretView.manning() || Mth.clamp(aiming(), 0, 1) > 0.5F;
    }
}
