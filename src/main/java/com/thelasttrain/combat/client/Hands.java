package com.thelasttrain.combat.client;

import com.thelasttrain.combat.Equipment;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.client.ClientTrain;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Where muzzles, lamps and ejection ports are in the world, taken from what was last drawn. */
final class Hands {
    /** Offsets from the holder's feet, in the frame of the holder's carriage when aboard. */
    private record Seen(long at, int carriage, Map<String, Vec3> points) {}

    private static final String[] POINTS = {"muzzle", "eject", "tip"};
    private static final Map<Integer, Seen> SEEN = new HashMap<>();

    private Hands() {}

    static Vec3 drawnFeet(Entity e, float partial) {
        return new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
    }

    static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }

    /** Called while a figure's item is drawn. {@code m} leads from weapon space to camera-relative world space. */
    static void drawn(LivingEntity e, Rig rig, Pose pose, Matrix4f m) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 feet = drawnFeet(e, partial());
        ClientTrain t = ClientTrain.get();
        int c = t == null ? -1 : TrainPhysics.ride(e).carriage;
        CarriagePose carriage = c < 0 ? null : t.framePose(c, partial());
        Map<String, Vec3> points = new HashMap<>();
        for (String name : POINTS) {
            Vector3f v = rig.point(pose, name);
            if (v != null) {
                m.transformPosition(v);
                Vec3 d = new Vec3(v.x, v.y, v.z).add(camera).subtract(feet);
                if (d.lengthSqr() < 25) { // inventory screens draw figures somewhere else entirely
                    points.put(name, carriage == null ? d : carriage.dirToLocal(d));
                }
            }
        }
        if (!points.isEmpty()) {
            SEEN.put(e.getId(), new Seen(Util.getMillis(), c, points));
        }
    }

    /** World position of a point of the held item as drawn at {@code partial}. */
    static Vec3 point(LivingEntity e, String name, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (e instanceof LocalPlayer p && mc.options.getCameraType().isFirstPerson() && p == mc.getCameraEntity()) {
            Vec3 own = FirstPerson.point(p, name, partial);
            if (own != null) {
                return own;
            }
        }
        Vec3 feet = drawnFeet(e, partial);
        Seen s = SEEN.get(e.getId());
        ClientTrain t = ClientTrain.get();
        if (s != null && Util.getMillis() - s.at < 250 && s.points.containsKey(name)) {
            Vec3 d = s.points.get(name);
            if (s.carriage < 0) {
                return feet.add(d);
            }
            if (t != null) {
                return feet.add(t.framePose(s.carriage, partial).dirToWorld(d));
            }
        }
        // Not drawn lately: out of view, so a guess is good enough.
        Vec3 look = e.getViewVector(partial);
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        double reach = e.getMainHandItem().getItem() instanceof Equipment q && q.twoHanded() ? 1.2 : 0.75;
        return feet.add(0, e.getEyeHeight() - 0.28, 0).add(look.scale(name.equals("eject") ? 0.4 : reach)).add(right.scale(0.24));
    }

    static void clear() {
        SEEN.clear();
    }

    static void tick() {
        long old = Util.getMillis() - 5000;
        SEEN.values().removeIf(s -> s.at < old);
    }
}
