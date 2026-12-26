package com.thelasttrain.combat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.CombatItems;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.combat.Equipment;
import com.thelasttrain.combat.Firearm;
import com.thelasttrain.combat.Tuning;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.mechanical.WorkPose;
import com.thelasttrain.mechanical.client.WorkPoses;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The player's own hands and what they hold. Positions are worked out in eye space with 16 units to a block, as in
 * tools/modelkit/combat/view.py, which draws the same picture outside the game.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class FirstPerson {
    /** The field of view hands are always drawn with. */
    private static final float HAND_FOV = 70;

    private static final Motion MAIN = new Motion("fp_");
    private static final Motion OFF = new Motion("fp_");
    private static final Spring SWAY_X = new Spring(13, 0.62F);
    private static final Spring SWAY_Y = new Spring(13, 0.62F);
    private static final Spring FALL = new Spring(12, 0.55F);
    private static final Spring LEAN = new Spring(9, 0.8F);
    private static final Spring KICK = new Spring(26, 0.72F);
    private static final Spring RISE = new Spring(19, 0.62F);
    private static final Spring ROLL = new Spring(17, 0.5F);

    private static ItemStack shown = ItemStack.EMPTY;
    private static int slot = -1;
    private static float lowered = 1;
    private static float offLowered = 1;
    private static float aim;
    private static float sprint;
    private static long lastNanos;
    private static float lastYaw;
    private static float lastPitch;
    private static long shotAt = -100_000;
    private static float worldFov = 70;

    /** From weapon space to eye space in blocks, as last drawn. */
    private static final Matrix4f DRAWN = new Matrix4f();
    private static Pose drawnPose = new Pose();
    @Nullable
    private static Rig drawnRig;
    private static final Matrix4f DRAWN_OFF = new Matrix4f();
    @Nullable
    private static Rig drawnOff;

    private FirstPerson() {}

    // ------------------------------------------------------------------ questions

    /** 0 from the hip, 1 with the sight in front of the eye. */
    static float aim() {
        return smooth(aim);
    }

    /** True once the weapon is up and may be used. */
    static boolean ready() {
        return lowered < 0.35F && sprint < 0.45F;
    }

    static float worldFov() {
        return worldFov;
    }

    /** World position of a point of the item in hand as it appears on screen, or null when there is none. */
    @Nullable
    static Vec3 point(LocalPlayer p, String name, float partial) {
        Rig rig = drawnRig != null && drawnRig.has(name) ? drawnRig : drawnOff;
        if (rig == null || !rig.has(name)) {
            return null;
        }
        Vector3f v = rig.point(rig == drawnRig ? drawnPose : new Pose(), name);
        (rig == drawnRig ? DRAWN : DRAWN_OFF).transformPosition(v);
        // The world is drawn with another field of view; the point has to line up on screen.
        float k = (float) (Math.tan(Math.toRadians(worldFov / 2)) / Math.tan(Math.toRadians(HAND_FOV / 2)));
        v.mul(k, k, 1);
        Minecraft.getInstance().gameRenderer.getMainCamera().rotation().transform(v);
        return p.getEyePosition(partial).add(v.x, v.y, v.z);
    }

    // ------------------------------------------------------------------ movement

    /** The weapon jumps back and up. */
    static void recoil(Tuning.Gun g) {
        shotAt = Util.getMillis();
        float r = g.recoilPitch();
        KICK.kick(0.5F + 0.42F * r);
        RISE.kick(0.7F + 1.75F * r);
        ROLL.kick((float) (Math.random() - 0.4) * (1.2F + r));
    }

    /** A blow landed on something: the weapon stops short. */
    static void jolt(float strength) {
        KICK.kick(strength);
        ROLL.kick(-strength * 2);
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    private static float towards(float now, boolean up, float upSeconds, float downSeconds, float dt) {
        return Mth.clamp(now + (up ? dt / upSeconds : -dt / downSeconds), 0, 1);
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        long now = Util.getNanos();
        float dt = Math.min(0.1F, (now - lastNanos) / 1.0E9F);
        lastNanos = now;
        if (p == null || mc.isPaused()) {
            return;
        }
        ItemStack held = p.getMainHandItem();
        ItemStack mine = held.getItem() instanceof Equipment ? held : ItemStack.EMPTY;
        boolean same = mine.getItem() == shown.getItem() && (slot == p.getInventory().selected || mine.isEmpty());
        boolean away = Downed.isDown(p) || TurretView.manning();
        if (!same) {
            lowered = towards(lowered, true, 0.12F, 1, dt);
            if (lowered >= 1 || shown.isEmpty()) {
                shown = mine;
                slot = p.getInventory().selected;
                lowered = 1;
                aim = 0;
                sprint = 0;
            }
        } else {
            shown = mine;
            boolean big = mine.getItem() instanceof Equipment e && e.twoHanded();
            lowered = towards(lowered, away, 0.15F, big ? 0.38F : 0.27F, dt);
        }
        boolean offUsable = !away && p.getOffhandItem().getItem() instanceof Equipment && !(held.getItem() instanceof Equipment e && e.twoHanded());
        offLowered = towards(offLowered, !offUsable || MAIN.busy() && held.getItem() instanceof Firearm && reloading(p), 0.18F, 0.25F, dt);

        Tuning.Gun gun = shown.getItem() instanceof Firearm f ? f.stats() : null;
        aim = towards(aim, gun != null && WeaponInput.aiming() && lowered < 0.5F, gun == null ? 0.2F : gun.aimTicks() / 20F, 0.16F, dt);
        boolean run = p.isSprinting() && p.input.hasForwardImpulse() && aim == 0 && !MAIN.busy() && Util.getMillis() - shotAt > 350;
        sprint = towards(sprint, run, 0.24F, 0.14F, dt);

        float dYaw = Mth.wrapDegrees(p.getYRot() - lastYaw);
        float dPitch = p.getXRot() - lastPitch;
        lastYaw = p.getYRot();
        lastPitch = p.getXRot();
        if (dt > 0) {
            SWAY_X.follow(Mth.clamp(dYaw / dt * 0.011F, -5, 5), dt);
            SWAY_Y.follow(Mth.clamp(dPitch / dt * 0.011F, -4, 4), dt);
        }
        FALL.follow(p.onGround() ? 0 : Mth.clamp((float) p.getDeltaMovement().y * -4.5F, -2.2F, 2.2F), dt);
        LEAN.follow(p.input.leftImpulse, dt);
        KICK.follow(0, dt);
        RISE.follow(0, dt);
        ROLL.follow(0, dt);
    }

    private static boolean reloading(LocalPlayer p) {
        HeldActions.Action a = HeldActions.of(p.getId());
        return a != null && !a.name().equals("fire");
    }

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        shown = ItemStack.EMPTY;
        lowered = 1;
        aim = 0;
        drawnRig = null;
        drawnOff = null;
        for (Spring s : new Spring[] {SWAY_X, SWAY_Y, FALL, LEAN, KICK, RISE, ROLL}) {
            s.reset();
        }
    }

    // ------------------------------------------------------------------ view

    @SubscribeEvent(priority = EventPriority.LOW)
    static void zoom(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) {
            return;
        }
        if (shown.getItem() instanceof Firearm f && aim > 0) {
            event.setFOV(event.getFOV() * (1 - f.stats().zoom() * aim()));
        }
        worldFov = (float) event.getFOV();
    }

    // ------------------------------------------------------------------ drawing

    @SubscribeEvent
    static void hands(RenderHandEvent event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) {
            return;
        }
        boolean offMine = p.getOffhandItem().getItem() instanceof Equipment;
        if (event.getHand() == InteractionHand.OFF_HAND) {
            if (!offMine && !(event.getItemStack().getItem() instanceof Equipment) && !(p.getMainHandItem().getItem() instanceof Equipment e && e.twoHanded())) {
                return;
            }
            event.setCanceled(true);
            if (offMine && offLowered < 1 && !p.isInvisible()) {
                off(event, p, (Equipment) p.getOffhandItem().getItem());
            } else {
                drawnOff = null;
            }
            return;
        }
        if (Downed.isDown(p) || TurretView.manning()) {
            event.setCanceled(true); // the hands are on the ground, or on the grips of the gun
            drawnRig = null;
            return;
        }
        if (!(shown.getItem() instanceof Equipment item)) {
            drawnRig = null;
            if (event.getItemStack().getItem() instanceof Equipment || p.getMainHandItem().getItem() instanceof Equipment) {
                event.setCanceled(true); // vanilla still lowers or already raises an item of ours
            }
            return;
        }
        event.setCanceled(true);
        if (lowered < 1 && !p.isInvisible()) {
            main(event, p, item);
        }
    }

    /** Walking, breathing room and lag behind the view, shared by both hands. */
    private static void carry(PoseStack ps, LocalPlayer p, float partial, float steady) {
        float free = 1 - 0.82F * steady;
        float phase = -(p.walkDist + (p.walkDist - p.walkDistO) * partial) * Mth.PI;
        float amount = Mth.lerp(partial, p.oBob, p.bob) * free * (Minecraft.getInstance().options.bobView().get() ? 1 : 0.25F) * 10;
        ps.translate(Mth.sin(phase) * amount * 0.75F / 16, (-Math.abs(Mth.cos(phase)) * amount * 1.1F + FALL.x * free) / 16, 0);
        ps.mulPose(Axis.ZP.rotationDegrees(Mth.sin(phase) * amount * 1.6F - LEAN.x * 1.8F * free));
        ps.mulPose(Axis.YP.rotationDegrees(SWAY_X.x * free));
        ps.mulPose(Axis.XP.rotationDegrees(SWAY_Y.x * free));
    }

    private static PoseStack eyeSpace(RenderHandEvent event) {
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.setIdentity();
        ps.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        return ps;
    }

    /** From weapon space to eye space, undoing the camera's rotation that the pose stack starts with. */
    private static Matrix4f inEye(PoseStack ps) {
        return new Matrix4f().rotation(Minecraft.getInstance().gameRenderer.getMainCamera().rotation().conjugate(new Quaternionf())).mul(ps.last().pose());
    }

    private static void main(RenderHandEvent event, LocalPlayer p, Equipment item) {
        String id = item.id();
        Rig rig = Rig.of(id);
        if (rig == null) {
            return;
        }
        Handling h = Handling.of(id);
        float partial = event.getPartialTick();
        float seconds = Util.getMillis() / 1000F;
        float a = smooth(aim);
        float run = smooth(sprint);
        HeldActions.Action action = HeldActions.of(p.getId());

        Pose rest = new Pose();
        Clip idle = rig.clip("fp_idle");
        if (idle != null) {
            idle.addTo(rest, seconds, 1 - 0.75F * a);
        }
        Clip sprinting = rig.clip("fp_sprint");
        if (sprinting != null && run > 0) {
            Pose r = new Pose();
            sprinting.addTo(r, seconds, 1);
            rest = Pose.mix(rest, r, run);
        }
        float repair = WorkPoses.blend(p, WorkPose.REPAIR, partial);
        Clip repairing = rig.clip("fp_repair_loop");
        if (repairing != null && repair > 0) {
            Pose r = new Pose();
            repairing.addTo(r, WorkPoses.time(p, partial) / 20, 1);
            rest = Pose.mix(rest, r, smooth(repair));
        }
        boolean empty = item instanceof Firearm && WeaponInput.rounds() == 0;
        Pose pose = MAIN.next(rig, id, action, empty, rest);

        // From the hip to the sight, then lowered for running or while another item comes up.
        Vector3f at = new Vector3f(h.hip());
        Quaternionf turn = Handling.turn(h.hipRot());
        Vector3f sight = a > 0 ? rig.point(new Pose(), "sight") : null;
        if (sight != null) {
            at.lerp(new Vector3f(-sight.x * 16, -sight.y * 16, -h.aimDistance() - sight.z * 16), a);
            at.y -= Mth.sin(a * Mth.PI) * 0.7F;
            turn.slerp(new Quaternionf(), a);
        }
        if (sprinting == null && run > 0) {
            float swing = Mth.sin((p.walkDist + (p.walkDist - p.walkDistO) * partial) * Mth.PI) * run;
            at.add(h.sprint().x * run + swing * 0.5F, h.sprint().y * run, h.sprint().z * run);
            turn.mul(new Quaternionf().slerp(Handling.turn(h.sprintRot()), run));
        }
        float down = smooth(lowered);
        at.y -= down * 10;
        turn.rotateLocalX((float) Math.toRadians(-38 * down));

        int light = lit(event.getPackedLight());
        PoseStack ps = eyeSpace(event);
        carry(ps, p, partial, a);
        ps.translate(at.x / 16, at.y / 16, at.z / 16);
        ps.mulPose(turn);
        float loose = 1 - 0.62F * a;
        ps.translate(0, 0, KICK.x * (1 - 0.35F * a) / 16);
        ps.mulPose(Axis.XP.rotationDegrees(RISE.x * loose));
        ps.mulPose(Axis.ZP.rotationDegrees(ROLL.x * loose));
        HeldItemRenderer.draw(rig, pose, ps, event.getMultiBufferSource(), light, OverlayTexture.NO_OVERLAY, HeldItemRenderer.glows(shown, action), Set.of());
        DRAWN.set(inEye(ps));
        drawnRig = rig;
        drawnPose = pose;
        ps.popPose();

        ps = eyeSpace(event);
        arm(ps, event, p, rig, pose, "arm_right", DRAWN, h.elbowRight(), h.armScale(), true, light);
        if (offLowered >= 1 || MAIN.busy() && offLowered > 0.8F) {
            arm(ps, event, p, rig, pose, "arm_left", DRAWN, h.elbowLeft(), h.armScale(), false, light);
        }
        ps.popPose();
    }

    /** A flashlight, radio or flare in the other hand, beside a one-handed item or nothing. */
    private static void off(RenderHandEvent event, LocalPlayer p, Equipment item) {
        Rig rig = Rig.of(item.id());
        if (rig == null) {
            return;
        }
        Handling h = Handling.of(item.id());
        float partial = event.getPartialTick();
        float a = smooth(aim);
        Pose rest = new Pose();
        Clip idle = rig.clip("fp_idle");
        if (idle != null) {
            idle.addTo(rest, Util.getMillis() / 1000F + 1.3F, 1);
        }
        HeldActions.Action action = HeldActions.of(p.getId());
        Pose pose = OFF.next(rig, item.id(), action, false, rest);
        PoseStack ps = eyeSpace(event);
        carry(ps, p, partial, a * 0.7F);
        float down = smooth(offLowered);
        ps.translate((-h.hip().x - 0.7F + a * 0.6F) / 16, (h.hip().y - down * 9 - a * 1.6F) / 16, h.hip().z / 16);
        ps.mulPose(Handling.turn(new Vector3f(h.hipRot().x - down * 30, -h.hipRot().y, -h.hipRot().z)));
        int light = lit(event.getPackedLight());
        HeldItemRenderer.draw(rig, pose, ps, event.getMultiBufferSource(), light, OverlayTexture.NO_OVERLAY,
            HeldItemRenderer.glows(p.getOffhandItem(), action), Rig.IN_HAND_ONLY);
        DRAWN_OFF.set(inEye(ps));
        drawnOff = rig;
        ps.popPose();
        ps = eyeSpace(event);
        Vector3f elbow = new Vector3f(h.elbowRight()).mul(-1, 1, 1);
        arm(ps, event, p, rig, pose, "arm_right", DRAWN_OFF, elbow, h.armScale(), false, light);
        ps.popPose();
    }

    /** The flash of a shot lights the hands for a moment. */
    private static int lit(int light) {
        float t = (Util.getMillis() - shotAt) / 70F;
        if (t >= 1) {
            return light;
        }
        int flash = Math.round(15 * (1 - t) * ClientSettings.flashes());
        return LightTexture.pack(Math.max(LightTexture.block(light), flash), LightTexture.sky(light));
    }

    /**
     * A forearm of the player's own skin from the palm towards a fixed elbow below the picture. The wrist bends freely, so the arm never
     * follows a swinging weapon out of the shoulder; its length stretches a little instead.
     */
    private static void arm(PoseStack ps, RenderHandEvent event, AbstractClientPlayer p, Rig rig, Pose pose, String bone, Matrix4f item, Vector3f elbow,
        float scale, boolean right, int light) {
        if (!rig.has(bone) || pose.of(bone)[6] < 0.01F) {
            return;
        }
        Vector3f palm = item.transformPosition(rig.point(pose, bone));
        Vector3f z = new Vector3f(elbow).div(16).sub(palm);
        float length = z.length() * 16;
        z.normalize();
        Vector3f x = new Vector3f(0, 1, 0).cross(z).normalize();
        Vector3f y = new Vector3f(z).cross(x);
        ps.pushPose();
        ps.mulPose(new Matrix4f(x.x, x.y, x.z, 0, y.x, y.y, y.z, 0, z.x, z.y, z.z, 0, palm.x, palm.y, palm.z, 1));
        ps.scale(scale, scale, Math.max(scale, length / 10.8F));
        ps.mulPose(Axis.ZP.rotationDegrees(180));
        ps.mulPose(Axis.XP.rotationDegrees(-90));
        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        ps.translate((right ? 1 : -1) * (slim ? 0.5F : 1) / 16, -8.5F / 16, 0);
        PlayerRenderer renderer = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(p);
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        MultiBufferSource buffers = event.getMultiBufferSource();
        part(ps, right ? model.rightArm : model.leftArm, buffers, RenderType.entitySolid(p.getSkin().texture()), light);
        if (p.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE)) {
            part(ps, right ? model.rightSleeve : model.leftSleeve, buffers, RenderType.entityTranslucent(p.getSkin().texture()), light);
        }
        ps.popPose();
    }

    private static void part(PoseStack ps, ModelPart part, MultiBufferSource buffers, RenderType type, int light) {
        PartPose was = part.storePose();
        boolean visible = part.visible;
        part.loadPose(PartPose.ZERO);
        part.visible = true;
        part.render(ps, buffers.getBuffer(type), light, OverlayTexture.NO_OVERLAY);
        part.loadPose(was);
        part.visible = visible;
    }

    /** True while a lit flashlight is in view in either hand. */
    static boolean flashlightShown(LocalPlayer p) {
        return p.getMainHandItem().getOrDefault(CombatItems.LIT, false) || drawnOff != null;
    }
}
