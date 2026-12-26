package com.thelasttrain.combat.client;

import com.thelasttrain.combat.Equipment;
import com.thelasttrain.combat.Firearm;
import com.thelasttrain.combat.FlashlightItem;
import com.thelasttrain.mechanical.WorkPose;
import com.thelasttrain.mechanical.client.WorkPoses;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** How other players hold and use the items: arm poses from the tp_ clips, joined with where they look and whether they aim. */
public final class ThirdPerson {
    private static final class Body {
        final Motion motion = new Motion("tp_");
        Pose pose = new Pose();
        String item = "";
        /** 0 with the weapon lowered, 1 at the shoulder. */
        float raised;
        long at;
    }

    private static final Map<Integer, Body> BODIES = new HashMap<>();

    private ThirdPerson() {}

    static void clear() {
        BODIES.clear();
    }

    static void tick() {
        long old = Util.getMillis() - 10_000;
        BODIES.values().removeIf(b -> b.at < old);
    }

    /** Called at the end of the vanilla pose. */
    public static void apply(PlayerModel<?> model, LivingEntity e, float limbSwing, float limbAmount, float headYaw, float headPitch) {
        if (!(e instanceof Player) || e.isVisuallySwimming() || e.isFallFlying()) {
            return;
        }
        if (TurretView.isGunner(e.getId())) {
            gunner(model, e, headPitch);
            return;
        }
        boolean rightHanded = e.getMainArm() == HumanoidArm.RIGHT;
        ModelPart mainArm = rightHanded ? model.rightArm : model.leftArm;
        ModelPart otherArm = rightHanded ? model.leftArm : model.rightArm;
        ItemStack main = e.getMainHandItem();
        ItemStack off = e.getOffhandItem();
        boolean two = false;
        if (main.getItem() instanceof Equipment item) {
            Rig rig = Rig.of(item.id());
            if (rig != null) {
                Body b = advance(e, rig, item);
                boolean gun = item instanceof Firearm;
                float follow = gun ? 0.25F + 0.75F * b.raised : item instanceof FlashlightItem ? 1 : 0.35F;
                float low = gun ? 1 - b.raised : 0;
                float stride = low * limbAmount * Mth.cos(limbSwing * 0.6662F) * 0.22F;
                set(mainArm, b.pose.of("right_arm"), rightHanded, headYaw, headPitch, follow, low * 0.62F + stride, -low * 0.12F);
                two = b.pose.moves("left_arm");
                if (two) {
                    set(otherArm, b.pose.of("left_arm"), rightHanded, headYaw, headPitch, follow, low * 0.62F + stride, -low * 0.12F);
                }
                two |= item.twoHanded();
            }
        }
        if (!two && off.getItem() instanceof FlashlightItem item) {
            Rig rig = Rig.of(item.id());
            Clip hold = rig == null ? null : rig.clip("tp_hold");
            if (hold != null) {
                Pose p = new Pose();
                hold.addTo(p, Util.getMillis() / 1000F, 1);
                set(otherArm, p.of("right_arm"), !rightHanded, headYaw, headPitch, 1, 0, 0);
            }
        }
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
    }

    /** Both hands on the grips. The gun swings about a point in front of the chest, so the grips sink when it points up. */
    private static void gunner(PlayerModel<?> model, LivingEntity e, float headPitch) {
        float up = -headPitch * Mth.DEG_TO_RAD;
        float shake = HeldActions.firedWithin(e.getId(), 0.12F) ? Mth.sin(Util.getMillis() * 0.09F) * 0.025F : 0;
        model.rightArm.xRot = model.leftArm.xRot = -0.98F + up * 0.45F + shake;
        model.rightArm.yRot = -0.24F;
        model.leftArm.yRot = 0.24F;
        model.rightArm.zRot = model.leftArm.zRot = 0;
        // Feet apart, one back, against the recoil.
        model.rightLeg.xRot = 0.28F;
        model.leftLeg.xRot = -0.16F;
        model.rightLeg.zRot = 0.07F;
        model.leftLeg.zRot = -0.07F;
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    /** Clips store the angles of a right-handed figure's arms, with the first two mirrored by the loader. */
    private static void set(ModelPart arm, float[] p, boolean asMade, float headYaw, float headPitch, float follow, float lower, float inward) {
        float s = asMade ? 1 : -1;
        arm.xRot = -p[0] + headPitch * Mth.DEG_TO_RAD * follow + lower;
        arm.yRot = (-p[1] + inward) * s + headYaw * Mth.DEG_TO_RAD * follow;
        arm.zRot = p[2] * s;
    }

    private static Body advance(LivingEntity e, Rig rig, Equipment item) {
        Body b = BODIES.computeIfAbsent(e.getId(), k -> new Body());
        long now = Util.getMillis();
        float dt = Math.min(0.1F, (now - b.at) / 1000F);
        b.at = now;
        HeldActions.Action action = HeldActions.of(e.getId());
        boolean up = HeldActions.aiming(e.getId()) || HeldActions.firedWithin(e.getId(), 2.2F) || b.motion.busy();
        b.raised = Mth.clamp(b.raised + (up && !(e.isSprinting() && !b.motion.busy()) ? dt / 0.16F : -dt / 0.3F), 0, 1);
        float seconds = now / 1000F + e.getId() % 7;
        Pose rest = new Pose();
        Clip hold = first(rig, "tp_aim", "tp_idle", "tp_hold");
        if (hold != null) {
            hold.addTo(rest, seconds, 1);
        }
        Clip repair = rig.clip("tp_repair");
        float work = WorkPoses.blend(e, WorkPose.REPAIR, Hands.partial());
        if (repair != null && work > 0) {
            Pose r = new Pose();
            repair.addTo(r, WorkPoses.time(e, Hands.partial()) / 20, 1);
            rest = Pose.mix(rest, r, work);
        }
        boolean empty = item instanceof Firearm f && f.loaded(e.getMainHandItem()) == 0;
        b.item = item.id();
        b.pose = b.motion.next(rig, item.id(), action, empty, rest);
        return b;
    }

    @Nullable
    private static Clip first(Rig rig, String... names) {
        for (String n : names) {
            if (rig.clip(n) != null) {
                return rig.clip(n);
            }
        }
        return null;
    }

    /** Pose of the item itself, matching the arms of this frame. */
    static Pose item(LivingEntity e, Rig rig, String id) {
        Body b = BODIES.get(e.getId());
        return b != null && b.item.equals(id) ? b.pose : new Pose();
    }
}
