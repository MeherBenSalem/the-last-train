package com.thelasttrain.combat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.thelasttrain.combat.CombatItems;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.combat.Equipment;
import com.thelasttrain.combat.FlareItem;
import com.thelasttrain.combat.FlashlightItem;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws the items of this module in inventories, on the ground and in the hands of figures. {@link FirstPerson} draws the player's own. */
final class HeldItemRenderer extends BlockEntityWithoutLevelRenderer {
    static final HeldItemRenderer INSTANCE = new HeldItemRenderer();
    /** Whose figure is being drawn, so that the item in its hand moves with it. */
    @Nullable
    static LivingEntity holder;

    private static final Pose REST = new Pose();

    private HeldItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    /** Draws a posed item in weapon space, in blocks. */
    static void draw(Rig rig, Pose pose, PoseStack ps, MultiBufferSource buffers, int light, int overlay, boolean glow, Set<String> hidden) {
        rig.draw(pose, ps, buffers.getBuffer(RenderType.entityCutoutNoCull(rig.texture)), light, overlay, hidden);
        if (glow && rig.glow != null) {
            rig.draw(pose, ps, buffers.getBuffer(RenderType.entityTranslucentEmissive(rig.glow)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, hidden);
        }
    }

    /** Whether the glowing parts are on. Lamps need switching on and flares lighting; dots and sights always glow. */
    static boolean glows(ItemStack stack, @Nullable HeldActions.Action action) {
        if (stack.getItem() instanceof FlashlightItem) {
            return stack.getOrDefault(CombatItems.LIT, false);
        }
        if (stack.getItem() instanceof FlareItem) {
            return action != null && (action.name().equals("strike") && action.seconds() > 0.32F && action.seconds() < 1.2F
                || action.name().equals("throw") && action.seconds() < 0.25F);
        }
        return true;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext where, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        if (!(stack.getItem() instanceof Equipment item)) {
            return;
        }
        String id = item.id();
        Rig rig = Rig.of(id);
        if (rig == null) {
            return;
        }
        Handling h = Handling.of(id);
        ps.pushPose();
        ps.translate(0.5, 0.5, 0.5);
        switch (where) {
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> held(rig, h, id, stack, ps, buffers, light, overlay);
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> { } // only reached by other mods' cameras; FirstPerson draws these
            case GROUND -> {
                float[] f = rig.fit(new Quaternionf());
                ps.scale(0.8F, 0.8F, 0.8F);
                ps.translate(-f[0], -f[1] - 0.1F, -f[2]);
                draw(rig, REST, ps, buffers, light, overlay, glows(stack, null), Rig.IN_HAND_ONLY);
            }
            default -> {
                Quaternionf turn = Handling.turn(h.guiRot());
                float[] f = rig.fit(turn);
                float s = 0.96F / Math.max(f[3], f[4]);
                ps.scale(s, s, s);
                ps.translate(-f[0], -f[1], -f[2]);
                ps.mulPose(turn);
                draw(rig, REST, ps, buffers, light, overlay, glows(stack, null), Rig.IN_HAND_ONLY);
            }
        }
        ps.popPose();
    }

    private static void held(Rig rig, Handling h, String id, ItemStack stack, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        LivingEntity e = holder;
        if (e instanceof Player p && (Downed.isDown(p) || TurretView.isGunner(p.getId()))) {
            return;
        }
        boolean main = e == null || e.getMainHandItem() == stack || e.getMainHandItem().getItem() == stack.getItem();
        if (e != null && !main && e.getMainHandItem().getItem() instanceof Equipment other && other.twoHanded()) {
            return; // both hands are on the weapon
        }
        ps.translate(0, -2 / 16F, 1.5F / 16);
        Vector3f at = h.tpOffset();
        ps.translate(at.x / 16, at.y / 16, at.z / 16);
        ps.mulPose(Handling.turn(h.tpRot()));
        ps.scale(h.tpScale(), h.tpScale(), h.tpScale());
        HeldActions.Action action = e == null ? null : HeldActions.of(e.getId());
        Pose pose = e != null && main ? ThirdPerson.item(e, rig, id) : REST;
        draw(rig, pose, ps, buffers, light, overlay, glows(stack, action), Rig.IN_HAND_ONLY);
        if (e != null) {
            Hands.drawn(e, rig, pose, ps.last().pose());
        }
    }
}
