package com.thelasttrain.rendering.train.client;

import com.thelasttrain.train.CarriagePose;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Block and sky light around one carriage: at four places along each side and at both ends of the roof, followed smoothly. */
final class WorldLight {
    static final float[] AT = {-7, -7 + 14 / 3F, 7 - 14 / 3F, 7};
    private final float[] goal = new float[20];
    /** [place][left block, left sky, right block, right sky], then front and rear roof as block, sky. */
    final float[] now = new float[20];
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private long sampled = Long.MIN_VALUE;
    private boolean first = true;

    void sample(ClientLevel level, CarriagePose p, long tick, int phase) {
        if (tick == sampled || (tick + phase) % 3 != 0 && !first) {
            return;
        }
        sampled = tick;
        for (int i = 0; i < 4; i++) {
            read(level, p, 2.85, 2.6, AT[i], i * 4);
            read(level, p, -2.85, 2.6, AT[i], i * 4 + 2);
        }
        read(level, p, 0, 5.6, 5, 16);
        read(level, p, 0, 5.6, -5, 18);
        if (first) {
            System.arraycopy(goal, 0, now, 0, now.length);
            first = false;
        }
    }

    private void read(ClientLevel level, CarriagePose p, double x, double y, double z, int at) {
        Vec3 w = p.toWorld(x, y, z);
        pos.set(w.x, w.y, w.z);
        goal[at] = level.getBrightness(LightLayer.BLOCK, pos);
        goal[at + 1] = level.getBrightness(LightLayer.SKY, pos);
    }

    void follow(float dt) {
        float k = 1 - (float) Math.exp(-dt * 7);
        for (int i = 0; i < now.length; i++) {
            now[i] += (goal[i] - now[i]) * k;
        }
    }

    /** Columns are the four places. */
    Matrix4f sides(Matrix4f out) {
        return out.set(now);
    }

    /** Block light at a point of the carriage, for shader packs; {@link #sky} likewise. */
    float at(float x, float y, float z, boolean inside, int channel) {
        float t = Mth.clamp((z + 7) / 4.6667F, 0, 2.9999F);
        int k = (int) t;
        float f = t - k;
        float left = Mth.lerp(f, now[k * 4 + channel], now[k * 4 + 4 + channel]);
        float right = Mth.lerp(f, now[k * 4 + 2 + channel], now[k * 4 + 6 + channel]);
        float side = Mth.lerp(inside ? Mth.clamp(x / 4.4F + 0.5F, 0, 1) : smooth((x + 1.6F) / 3.2F), right, left);
        if (inside) {
            return side;
        }
        float roof = Mth.lerp(Mth.clamp(z / 14 + 0.5F, 0, 1), now[18 + channel], now[16 + channel]);
        return Mth.lerp(smooth((y - 4) / 0.6F), side, roof);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
