package com.thelasttrain.creatures.boss.rig;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Where every bone is at one moment. Clips are laid over each other, then limbs are bent so that hands and feet reach exact places.
 * tools/modelkit/bosses/rig.py does the same sums when clips are made.
 */
public final class Pose {
    private static final float RAD = (float) (Math.PI / 180);

    public final Skeleton skeleton;
    private final Quaternionf[] rotation;
    private final Vector3f[] position;
    private final Vector3f[] scale;
    private final Matrix4f[] matrix;
    private final float[] v = new float[3];
    private final Quaternionf q = new Quaternionf();

    public Pose(Skeleton skeleton) {
        this.skeleton = skeleton;
        int n = skeleton.size();
        rotation = new Quaternionf[n];
        position = new Vector3f[n];
        scale = new Vector3f[n];
        matrix = new Matrix4f[n];
        for (int i = 0; i < n; i++) {
            rotation[i] = new Quaternionf();
            position[i] = new Vector3f();
            scale[i] = new Vector3f(1);
            matrix[i] = new Matrix4f();
        }
    }

    // ------------------------------------------------------------------ clips

    /** Takes the pose of a clip at a time in seconds. */
    public Pose set(Clip clip, float time) {
        return over(clip, time, 1);
    }

    /** Moves the whole pose towards a clip; weight 1 replaces it. */
    public Pose over(Clip clip, float time, float weight) {
        if (weight <= 0) {
            return this;
        }
        float t = clip.wrap(time);
        for (int i = 0; i < rotation.length; i++) {
            v[0] = v[1] = v[2] = 0;
            if (clip.rotation[i] != null) {
                clip.rotation[i].sample(t, v);
            }
            q.rotationZYX(v[2] * RAD, -v[1] * RAD, -v[0] * RAD);
            v[0] = v[1] = v[2] = 0;
            if (clip.position[i] != null) {
                clip.position[i].sample(t, v);
            }
            float px = -v[0];
            float py = v[1];
            float pz = v[2];
            v[0] = v[1] = v[2] = 1;
            if (clip.scale[i] != null) {
                clip.scale[i].sample(t, v);
            }
            if (weight >= 1) {
                rotation[i].set(q);
                position[i].set(px, py, pz);
                scale[i].set(v[0], v[1], v[2]);
            } else {
                rotation[i].slerp(q, weight);
                position[i].lerp(new Vector3f(px, py, pz), weight);
                scale[i].lerp(new Vector3f(v[0], v[1], v[2]), weight);
            }
        }
        return this;
    }

    /** Turns a bone further, in the file's degrees, after its own rotation. */
    public Pose turn(int bone, float rx, float ry, float rz) {
        rotation[bone].mul(q.rotationZYX(rz * RAD, -ry * RAD, -rx * RAD));
        return this;
    }

    public Pose move(int bone, float x, float y, float z) {
        position[bone].add(x, y, z);
        return this;
    }

    public Quaternionf rotation(int bone) {
        return rotation[bone];
    }

    // ------------------------------------------------------------------ places

    /** Bone space (places of the bind pose) to model space, worked out from the root each time. */
    private Matrix4f chain(int bone, Matrix4f out) {
        if (skeleton.parent[bone] >= 0) {
            chain(skeleton.parent[bone], out);
        } else {
            out.identity();
        }
        return local(bone, out);
    }

    private Matrix4f local(int bone, Matrix4f m) {
        Vector3f p = skeleton.pivot[bone];
        return m.translate(p.x + position[bone].x, p.y + position[bone].y, p.z + position[bone].z).rotate(rotation[bone])
            .scale(scale[bone]).translate(-p.x, -p.y, -p.z);
    }

    /** Where a bone's joint is, in model units. Usable while the pose is still being bent. */
    public Vector3f joint(int bone) {
        return chain(bone, new Matrix4f()).transformPosition(new Vector3f(skeleton.pivot[bone]));
    }

    private Quaternionf orientation(int bone) {
        Quaternionf out = new Quaternionf();
        for (int b = bone; b >= 0; b = skeleton.parent[b]) {
            out.premul(rotation[b]);
        }
        return out;
    }

    /** Call once when nothing changes any more; {@link #matrix} and {@link #place} are valid from then on. */
    public Pose finish() {
        for (int i = 0; i < matrix.length; i++) {
            if (skeleton.parent[i] >= 0) {
                matrix[i].set(matrix[skeleton.parent[i]]);
            } else {
                matrix[i].identity();
            }
            local(i, matrix[i]);
        }
        return this;
    }

    /** Takes over the finished places of another pose of the same skeleton. */
    public void copy(Pose other) {
        for (int i = 0; i < matrix.length; i++) {
            matrix[i].set(other.matrix[i]);
        }
    }

    public Matrix4f matrix(int bone) {
        return matrix[bone];
    }

    /** Model units of the bone's joint in the finished pose. */
    public Vector3f place(int bone) {
        return matrix[bone].transformPosition(new Vector3f(skeleton.pivot[bone]));
    }

    /** Model units of a spot fixed to a bone; {@code at} is given in the bind pose. */
    public Vector3f place(int bone, Vector3f at) {
        return matrix[bone].transformPosition(new Vector3f(at));
    }

    // ------------------------------------------------------------------ limbs

    /** Rotation whose Y axis is {@code up} and whose -Z axis leans towards {@code front}. */
    public static Quaternionf basis(Vector3f up, Vector3f front) {
        Vector3f y = new Vector3f(up).normalize();
        Vector3f z = new Vector3f(front).negate();
        z.sub(new Vector3f(y).mul(z.dot(y)));
        if (z.lengthSquared() < 1.0E-8F) {
            z.set(1, 0, 0).sub(new Vector3f(y).mul(y.x));
        }
        z.normalize();
        Vector3f x = new Vector3f(y).cross(z);
        return new Matrix3f(x, y, z).getNormalizedRotation(new Quaternionf());
    }

    /** Gives a bone this orientation in model space. */
    public void orient(int bone, Quaternionf world) {
        int up = skeleton.parent[bone];
        rotation[bone].set(up < 0 ? world : orientation(up).conjugate().mul(world));
    }

    private float length(int a, int b) {
        return skeleton.pivot[a].distance(skeleton.pivot[b]);
    }

    /**
     * Bends two bones so that the end joint comes to {@code target} (model units), as far as they reach. A knee points towards
     * {@code pole}; an elbow does too, but the limb faces the other way.
     */
    public void limb(int upper, int lower, int end, Vector3f target, Vector3f pole, boolean elbow) {
        Vector3f a = joint(upper);
        float l1 = length(upper, lower);
        float l2 = length(lower, end);
        Vector3f d = new Vector3f(target).sub(a);
        float dist = Math.clamp(d.length(), Math.abs(l1 - l2) + 0.5F, (l1 + l2) * 0.999F);
        d.normalize();
        Vector3f side = across(pole, d);
        float ca = Math.clamp((l1 * l1 + dist * dist - l2 * l2) / (2 * l1 * dist), -1, 1);
        Vector3f knee = new Vector3f(a).add(new Vector3f(d).mul(l1 * ca)).add(new Vector3f(side).mul(l1 * (float) Math.sqrt(1 - ca * ca)));
        Vector3f tip = new Vector3f(a).add(new Vector3f(d).mul(dist));
        Vector3f face = elbow ? side.negate() : side;
        orient(upper, basis(a.sub(knee), face));
        orient(lower, basis(knee.sub(tip), face));
    }

    /** Three bones; the last two keep {@code bend} degrees between them and act as one. The limb faces away from the pole. */
    public void reach(int upper, int mid, int low, int end, Vector3f target, Vector3f pole, float bend) {
        float l1 = length(upper, mid);
        float l2 = length(mid, low);
        float l3 = length(low, end);
        float chord = (float) Math.sqrt(l2 * l2 + l3 * l3 + 2 * l2 * l3 * Math.cos(bend * RAD));
        Vector3f a = joint(upper);
        Vector3f d = new Vector3f(target).sub(a);
        float dist = Math.clamp(d.length(), Math.abs(l1 - chord) + 0.5F, (l1 + chord) * 0.999F);
        d.normalize();
        Vector3f side = across(pole, d);
        float ca = Math.clamp((l1 * l1 + dist * dist - chord * chord) / (2 * l1 * dist), -1, 1);
        Vector3f p1 = new Vector3f(a).add(new Vector3f(d).mul(l1 * ca)).add(new Vector3f(side).mul(l1 * (float) Math.sqrt(1 - ca * ca)));
        Vector3f tip = new Vector3f(a).add(new Vector3f(d).mul(dist));
        Vector3f e = new Vector3f(tip).sub(p1).div(chord);
        Vector3f s2 = across(side, e);
        float cb = Math.clamp((l2 * l2 + chord * chord - l3 * l3) / (2 * l2 * chord), -1, 1);
        Vector3f p2 = new Vector3f(p1).add(e.mul(l2 * cb)).add(s2.mul(l2 * (float) Math.sqrt(1 - cb * cb)));
        Vector3f face = side.negate();
        orient(upper, basis(a.sub(p1), face));
        orient(mid, basis(new Vector3f(p1).sub(p2), face));
        orient(low, basis(p2.sub(tip), face));
    }

    /**
     * Puts a foot down.
     *
     * @param bones upper leg, shin, ankle, foot
     * @param toe where the ball of the foot rests, model units
     * @param heel degrees the ankle leans back
     * @param tilt degrees the toes point down
     * @param yaw degrees the foot turns to the creature's left
     * @param out sideways direction of the knee: -1 for the left leg, 1 for the right
     */
    public void leg(int[] bones, Vector3f toe, float heel, float tilt, float yaw, float out) {
        Vector3f fwd = new Vector3f((float) -Math.sin(yaw * RAD), 0, (float) -Math.cos(yaw * RAD));
        float l3 = length(bones[2], bones[3]);
        Vector3f ankle = new Vector3f(toe).add(0, l3 * (float) Math.cos(heel * RAD), 0).sub(new Vector3f(fwd).mul(l3 * (float) Math.sin(heel * RAD)));
        limb(bones[0], bones[1], bones[2], ankle, new Vector3f(fwd).add(out * 0.12F, 0, 0), false);
        orient(bones[2], basis(joint(bones[2]).sub(toe), fwd));
        float c = (float) Math.cos(tilt * RAD);
        float s = (float) Math.sin(tilt * RAD);
        orient(bones[3], basis(new Vector3f(0, c, 0).add(new Vector3f(fwd).mul(s)), new Vector3f(fwd).sub(0, s, 0)));
    }

    private static Vector3f across(Vector3f pole, Vector3f d) {
        Vector3f side = new Vector3f(pole).sub(new Vector3f(d).mul(pole.dot(d)));
        return side.lengthSquared() < 1.0E-8F ? side.set(0, 1, 0) : side.normalize();
    }

    /** Remembers the rotation of some bones, so that a bend can be mixed in only partly. */
    public Quaternionf[] keep(int... bones) {
        Quaternionf[] out = new Quaternionf[bones.length];
        for (int i = 0; i < bones.length; i++) {
            out[i] = new Quaternionf(rotation[bones[i]]);
        }
        return out;
    }

    /** Goes back towards remembered rotations: 0 all the way, 1 not at all. */
    public void mix(int[] bones, Quaternionf[] kept, float weight) {
        for (int i = 0; i < bones.length && weight < 1; i++) {
            Quaternionf now = new Quaternionf(rotation[bones[i]]);
            rotation[bones[i]].set(kept[i]).slerp(now, Math.max(0, weight));
        }
    }
}
