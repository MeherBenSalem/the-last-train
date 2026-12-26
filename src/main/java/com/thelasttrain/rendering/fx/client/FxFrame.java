package com.thelasttrain.rendering.fx.client;

import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.client.ClientTrain;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The camera and train as they are drawn this frame. */
public final class FxFrame {
    public static final FxFrame NOW = new FxFrame();

    public double x;
    public double y;
    public double z;
    public float partial;
    public final Vector3f right = new Vector3f();
    public final Vector3f up = new Vector3f();
    public final Vector3f forward = new Vector3f();
    public final Matrix4f modelView = new Matrix4f();
    public final Matrix4f projection = new Matrix4f();
    public final Matrix4f inverse = new Matrix4f();
    /** Camera movement in blocks per tick. */
    public Vec3 velocity = Vec3.ZERO;
    @Nullable
    public ClientTrain train;
    private final CarriagePose[] poses = new CarriagePose[8];
    /** The carriage whose interior the camera is in, or -1. */
    public int inside = -1;
    /** From camera-relative world space into that carriage. */
    final Matrix4f toCarriage = new Matrix4f();

    private FxFrame() {}

    void begin(Camera camera, float partialTick, Matrix4f view, Matrix4f proj) {
        Vec3 p = camera.getPosition();
        x = p.x;
        y = p.y;
        z = p.z;
        partial = partialTick;
        right.set(camera.getLeftVector()).negate();
        up.set(camera.getUpVector());
        forward.set(camera.getLookVector());
        modelView.set(view);
        projection.set(proj);
        projection.mul(modelView, inverse).invert();
        train = ClientTrain.get();
        inside = -1;
        for (int i = 0; train != null && i < train.carriages(); i++) {
            poses[i] = train.framePose(i, partialTick);
            Vec3 l = poses[i].toLocal(p);
            if (indoors(l)) {
                inside = i;
                CarriagePose c = poses[i];
                Vec3 ex = c.dirToLocal(1, 0, 0);
                Vec3 ey = c.dirToLocal(0, 1, 0);
                Vec3 ez = c.dirToLocal(0, 0, 1);
                toCarriage.set((float) ex.x, (float) ex.y, (float) ex.z, 0, (float) ey.x, (float) ey.y, (float) ey.z, 0,
                    (float) ez.x, (float) ez.y, (float) ez.z, 0, (float) l.x, (float) l.y, (float) l.z, 1);
            }
        }
    }

    public static boolean indoors(Vec3 local) {
        return Math.abs(local.x) < 2.3 && local.y > 1.15 && local.y < 4.35 && Math.abs(local.z) < 7.95;
    }

    /** Pose of a carriage as drawn this frame. Only valid while {@link #train} is not null. */
    public CarriagePose pose(int carriage) {
        return poses[carriage];
    }

    double distance(double px, double py, double pz) {
        return Math.sqrt((px - x) * (px - x) + (py - y) * (py - y) + (pz - z) * (pz - z));
    }
}
