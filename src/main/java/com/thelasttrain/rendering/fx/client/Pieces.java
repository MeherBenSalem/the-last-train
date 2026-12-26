package com.thelasttrain.rendering.fx.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.thelasttrain.environment.PiecePayload;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** What falls when structures collapse: rigid chunks of the real wall, and small tumbling rubble. Purely visual. */
public final class Pieces {
    private static final double GRAVITY = 0.045;

    /** One chunk of a structure, kept as a mesh on the graphics card. */
    private static final class Chunk {
        VertexBuffer mesh;
        double x;
        double y;
        double z;
        double px;
        double py;
        double pz;
        double vx;
        double vy;
        double vz;
        final Quaternionf rot = new Quaternionf();
        final Quaternionf prevRot = new Quaternionf();
        final Vector3f spin = new Vector3f();
        /** Middle of the piece within its mesh. */
        float cx;
        float cy;
        float cz;
        float half;
        float reach;
        float dust;
        int age;
        int rested = -1;
        BlockState[] sample;
        int cells;
    }

    /** One lump of rubble. */
    private static final class Lump {
        double x;
        double y;
        double z;
        double px;
        double py;
        double pz;
        double vx;
        double vy;
        double vz;
        float size;
        float rx;
        float ry;
        float prx;
        float pry;
        float srx;
        float sry;
        int age;
        int life;
        boolean rests;
        TextureAtlasSprite sprite;
        float u;
        float v;
        int tint;
        int light;
    }

    private static final List<Chunk> CHUNKS = new ArrayList<>();
    private static final List<Lump> LUMPS = new ArrayList<>();
    private static final BlockPos.MutableBlockPos AT = new BlockPos.MutableBlockPos();

    private Pieces() {}

    static void clear() {
        CHUNKS.forEach(c -> c.mesh.close());
        CHUNKS.clear();
        LUMPS.clear();
    }

    static int count() {
        return CHUNKS.size();
    }

    static int lumps() {
        return LUMPS.size();
    }

    // ------------------------------------------------------------------ breaking loose

    public static void accept(ClientLevel level, PiecePayload p) {
        if (p.clear()) {
            clear();
            return;
        }
        byte[] cells = p.cells();
        int n = cells.length / 3;
        if (n == 0) {
            return;
        }
        BlockPos o = p.origin();
        Vec3 middle = Vec3.ZERO;
        int ax = 0;
        int ay = 0;
        int az = 0;
        for (int i = 0; i < n; i++) {
            middle = middle.add(cells[i * 3] + 0.5, cells[i * 3 + 1] + 0.5, cells[i * 3 + 2] + 0.5);
            ax = Math.max(ax, cells[i * 3] + 1);
            ay = Math.max(ay, cells[i * 3 + 1] + 1);
            az = Math.max(az, cells[i * 3 + 2] + 1);
        }
        middle = middle.scale(1.0 / n);
        double wx = o.getX() + middle.x;
        double wy = o.getY() + middle.y;
        double wz = o.getZ() + middle.z;
        double distance = FxFrame.NOW.distance(wx, wy, wz);
        BlockState[] sample = new BlockState[Math.min(n, 8)];
        for (int i = 0; i < sample.length; i++) {
            int k = i * n / sample.length;
            sample[i] = level.getBlockState(AT.set(o.getX() + cells[k * 3], o.getY() + cells[k * 3 + 1], o.getZ() + cells[k * 3 + 2]));
        }
        CameraShake.at(distance, 0.10F + 0.12F * p.dust(), 45, 16);
        // Dust bursts out of the cracks.
        int puffs = Particles.amount(1.5F + p.dust() * 3, com.thelasttrain.rendering.fx.FxCatalog.Budget.HIGH, distance);
        for (int i = 0; i < puffs; i++) {
            Particles.spawn("dust", -1, wx + Particles.bell() * ax * 0.7, wy + Particles.bell() * ay * 0.7, wz + Particles.bell() * az * 0.7,
                p.velocity().x + Particles.bell() * 0.08, Particles.bell() * 0.05, p.velocity().z + Particles.bell() * 0.08);
        }
        rubble(level, wx, wy, wz, Math.max(ax, az) * 0.5, 2 + n / 24, sample, p.velocity(), 0.08);
        if (distance > Math.max(160, com.thelasttrain.configuration.ClientSettings.effectDistance() * 1.6) || CHUNKS.size() >= Quality.pieces()) {
            return;
        }
        Chunk c = new Chunk();
        c.mesh = build(level, o, cells, n);
        if (c.mesh == null) {
            return;
        }
        c.x = c.px = wx;
        c.y = c.py = wy;
        c.z = c.pz = wz;
        c.vx = p.velocity().x;
        c.vy = p.velocity().y;
        c.vz = p.velocity().z;
        c.cx = (float) middle.x;
        c.cy = (float) middle.y;
        c.cz = (float) middle.z;
        c.half = Math.max(0.5F, Math.min(ay, Math.min(ax, az)) * 0.5F);
        c.reach = Math.max(ax, Math.max(ay, az));
        c.spin.set((float) p.spin().x, (float) p.spin().y, (float) p.spin().z);
        c.dust = p.dust();
        c.sample = sample;
        c.cells = n;
        CHUNKS.add(c);
    }

    @Nullable
    private static VertexBuffer build(ClientLevel level, BlockPos o, byte[] cells, int n) {
        PieceView view = new PieceView(level, o);
        for (int i = 0; i < n; i++) {
            BlockPos at = o.offset(cells[i * 3], cells[i * 3 + 1], cells[i * 3 + 2]);
            view.states.put(at.asLong(), level.getBlockState(at));
        }
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        RandomSource random = RandomSource.create();
        PoseStack pose = new PoseStack();
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(n * 6 * 4 * 32)) {
            BufferBuilder b = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            for (int i = 0; i < n; i++) {
                BlockPos at = o.offset(cells[i * 3], cells[i * 3 + 1], cells[i * 3 + 2]);
                BlockState state = view.getBlockState(at);
                if (state.getRenderShape() != RenderShape.MODEL) {
                    continue;
                }
                pose.pushPose();
                pose.translate(cells[i * 3], cells[i * 3 + 1], cells[i * 3 + 2]);
                random.setSeed(state.getSeed(at));
                blocks.renderBatched(state, at, view, pose, b, true, random);
                pose.popPose();
            }
            MeshData mesh = b.build();
            if (mesh == null) {
                return null;
            }
            VertexBuffer vb = new VertexBuffer(VertexBuffer.Usage.STATIC);
            vb.bind();
            vb.upload(mesh);
            VertexBuffer.unbind();
            return vb;
        }
    }

    /** The blocks of one piece on their own; light still comes from the world around them. */
    private static final class PieceView implements BlockAndTintGetter {
        final Long2ObjectOpenHashMap<BlockState> states = new Long2ObjectOpenHashMap<>();
        final ClientLevel level;
        final int sky;
        final int block;

        PieceView(ClientLevel level, BlockPos near) {
            this.level = level;
            int s = 0;
            int b = 0;
            for (Direction d : Direction.values()) {
                BlockPos p = near.relative(d, 3);
                s = Math.max(s, level.getBrightness(LightLayer.SKY, p));
                b = Math.max(b, level.getBrightness(LightLayer.BLOCK, p));
            }
            sky = Math.max(s - 3, 4);
            block = Math.max(b - 3, 0);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            BlockState s = states.get(pos.asLong());
            return s == null ? Blocks.AIR.defaultBlockState() : s;
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return Fluids.EMPTY.defaultFluidState();
        }

        @Nullable
        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public float getShade(Direction d, boolean shade) {
            return level.getShade(d, shade);
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return level.getLightEngine();
        }

        @Override
        public int getBrightness(LightLayer layer, BlockPos pos) {
            // Fresh breaks were inside the wall a moment ago; the world has no light there yet.
            return level.getBlockState(pos).isSolidRender(level, pos) ? layer == LightLayer.SKY ? sky : block : level.getBrightness(layer, pos);
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return level.getBlockTint(pos, resolver);
        }

        @Override
        public int getHeight() {
            return level.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return level.getMinBuildHeight();
        }
    }

    /** Throws {@code n} lumps with the texture of one of the given blocks. */
    static void rubble(ClientLevel level, double x, double y, double z, double radius, float n, BlockState[] of, Vec3 velocity, double burst) {
        double distance = FxFrame.NOW.distance(x, y, z);
        int count = Particles.amount(n, com.thelasttrain.rendering.fx.FxCatalog.Budget.HIGH, distance);
        for (int i = 0; i < count && LUMPS.size() < Quality.chips(); i++) {
            BlockState s = of[Particles.RANDOM.nextInt(of.length)];
            if (s.isAir()) {
                continue;
            }
            Lump l = new Lump();
            l.x = l.px = x + Particles.bell() * radius;
            l.y = l.py = y + Particles.bell() * radius * 0.6;
            l.z = l.pz = z + Particles.bell() * radius;
            l.vx = velocity.x + Particles.bell() * burst;
            l.vy = velocity.y + Particles.rnd() * burst;
            l.vz = velocity.z + Particles.bell() * burst;
            l.size = 0.07F + 0.22F * Particles.rnd() * Particles.rnd();
            l.srx = Particles.rnd(-26, 26);
            l.sry = Particles.rnd(-26, 26);
            l.life = 90 + Particles.RANDOM.nextInt(120);
            l.sprite = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(s);
            l.u = Particles.rnd(0, 0.7F);
            l.v = Particles.rnd(0, 0.7F);
            int c = Minecraft.getInstance().getBlockColors().getColor(s, level, AT.set(x, y, z), 0);
            l.tint = c == -1 || s.is(Blocks.GRASS_BLOCK) ? 0xFFFFFF : c;
            LUMPS.add(l);
        }
    }

    // ------------------------------------------------------------------ falling

    private static boolean solid(ClientLevel level, double x, double y, double z) {
        return level.getBlockState(AT.set(x, y, z)).blocksMotion();
    }

    static void tick(ClientLevel level) {
        for (int i = CHUNKS.size() - 1; i >= 0; i--) {
            Chunk c = CHUNKS.get(i);
            c.px = c.x;
            c.py = c.y;
            c.pz = c.z;
            c.prevRot.set(c.rot);
            if (++c.age > 420 || c.y < level.getMinBuildHeight() - 10) {
                remove(i);
                continue;
            }
            if (c.rested >= 0) { // sinks into its own rubble once the dust hides it
                if (++c.rested > 55) {
                    c.y -= 0.05;
                }
                if (c.rested > 55 + c.reach * 20) {
                    remove(i);
                }
                continue;
            }
            c.vy -= GRAVITY;
            c.vx *= 0.995;
            c.vy *= 0.992;
            c.vz *= 0.995;
            c.x += c.vx;
            c.y += c.vy;
            c.z += c.vz;
            float w = c.spin.length();
            if (w > 1.0E-5F) {
                c.rot.premul(new Quaternionf().rotationAxis(w, c.spin.x / w, c.spin.y / w, c.spin.z / w));
            }
            c.spin.mul(1.012F); // a falling slab turns faster and faster
            if (c.age % 3 == 0 && c.vy < -0.2) {
                int trail = Particles.amount(0.8F * c.dust, com.thelasttrain.rendering.fx.FxCatalog.Budget.MED, FxFrame.NOW.distance(c.x, c.y, c.z));
                for (int k = 0; k < trail; k++) {
                    Particles.spawn("dust", -1, c.x + Particles.bell() * c.reach * 0.4, c.y + c.half, c.z + Particles.bell() * c.reach * 0.4, c.vx * 0.3,
                        c.vy * 0.25, c.vz * 0.3);
                }
            }
            if (c.age > 9 && c.vy < 0 && solid(level, c.x, c.y - c.half * 0.8, c.z)) {
                land(level, c);
            }
        }
        for (int i = LUMPS.size() - 1; i >= 0; i--) {
            Lump l = LUMPS.get(i);
            if (++l.age >= l.life) {
                LUMPS.set(i, LUMPS.getLast());
                LUMPS.removeLast();
                continue;
            }
            l.px = l.x;
            l.py = l.y;
            l.pz = l.z;
            l.prx = l.rx;
            l.pry = l.ry;
            if (l.age % 4 == 1) {
                l.light = SceneLights.blockLight(level, AT.set(l.x, l.y, l.z));
            }
            if (l.rests) {
                continue;
            }
            l.vy = l.vy * 0.985 - 0.042;
            l.rx += l.srx;
            l.ry += l.sry;
            double ny = l.y + l.vy;
            if (solid(level, l.x, ny - l.size, l.z) && !solid(level, l.x, l.y + 0.2, l.z)) {
                ny = Math.floor(ny - l.size) + 1 + l.size;
                l.vy = -l.vy * 0.32;
                l.vx *= 0.55;
                l.vz *= 0.55;
                l.srx *= 0.5F;
                l.sry *= 0.5F;
                if (l.vy < 0.05) {
                    l.rests = true;
                }
            } else if (l.age > 6 && solid(level, l.x + l.vx, ny, l.z + l.vz)) {
                l.vx *= -0.3;
                l.vz *= -0.3;
            }
            l.x += l.vx;
            l.y = ny;
            l.z += l.vz;
        }
    }

    private static void remove(int i) {
        CHUNKS.get(i).mesh.close();
        CHUNKS.remove(i);
    }

    private static void land(ClientLevel level, Chunk c) {
        float hit = (float) Math.min(1.6, -c.vy * 1.3);
        double distance = FxFrame.NOW.distance(c.x, c.y, c.z);
        float mass = Mth.clamp(c.cells / 60F, 0.25F, 2.5F);
        int n = Particles.amount(3 + 5 * hit * mass, com.thelasttrain.rendering.fx.FxCatalog.Budget.HIGH, distance);
        for (int i = 0; i < n; i++) {
            double a = Particles.rnd(0, Mth.TWO_PI);
            double v = (0.10 + 0.22 * hit) * Particles.rnd(0.4F, 1.1F);
            Particles.spawn(i % 3 == 0 ? "dust_big" : "dust", -1, c.x + Math.sin(a) * c.reach * 0.3, c.y - c.half * 0.5, c.z + Math.cos(a) * c.reach * 0.3,
                Math.sin(a) * v, 0.05 * hit * Particles.rnd(), Math.cos(a) * v);
        }
        rubble(level, c.x, c.y, c.z, c.reach * 0.35, (3 + 7 * hit) * mass, c.sample, new Vec3(c.vx * 0.4, 0.05, c.vz * 0.4), 0.24 * hit + 0.05);
        CameraShake.at(distance, 0.22F * hit * mass, 42, 14);
        if (hit > 0.45F && c.age < 200 && c.vy < -0.3) {
            c.y += -c.vy * 0.4;
            c.vy *= -0.16;
            c.vx *= 0.5;
            c.vz *= 0.5;
            c.spin.mul(0.45F);
            c.age = 200; // the next contact is the last
        } else {
            c.rested = 0;
        }
    }

    // ------------------------------------------------------------------ drawing

    static void draw(Matrix4f projection) {
        FxFrame f = FxFrame.NOW;
        Minecraft mc = Minecraft.getInstance();
        if (!CHUNKS.isEmpty()) {
            RenderType type = RenderType.cutoutMipped();
            type.setupRenderState();
            Matrix4f m = new Matrix4f();
            Quaternionf q = new Quaternionf();
            for (Chunk c : CHUNKS) {
                double x = Mth.lerp(f.partial, c.px, c.x) - f.x;
                double y = Mth.lerp(f.partial, c.py, c.y) - f.y;
                double z = Mth.lerp(f.partial, c.pz, c.z) - f.z;
                if (x * f.forward.x + y * f.forward.y + z * f.forward.z < -c.reach) {
                    continue;
                }
                c.prevRot.slerp(c.rot, f.partial, q);
                m.set(f.modelView).translate((float) x, (float) y, (float) z).rotate(q).translate(-c.cx, -c.cy, -c.cz);
                c.mesh.bind();
                c.mesh.drawWithShader(m, projection, RenderSystem.getShader());
            }
            VertexBuffer.unbind();
            type.clearRenderState();
        }
        if (!LUMPS.isEmpty()) {
            MultiBufferSource.BufferSource source = mc.renderBuffers().bufferSource();
            VertexConsumer out = source.getBuffer(RenderType.entitySolid(TextureAtlas.LOCATION_BLOCKS));
            PoseStack pose = new PoseStack();
            for (Lump l : LUMPS) {
                double x = Mth.lerp(f.partial, l.px, l.x) - f.x;
                double y = Mth.lerp(f.partial, l.py, l.y) - f.y;
                double z = Mth.lerp(f.partial, l.pz, l.z) - f.z;
                if (x * f.forward.x + y * f.forward.y + z * f.forward.z < 0) {
                    continue;
                }
                float left = l.life - l.age - f.partial;
                float size = l.size * Math.min(1, left / 14);
                pose.pushPose();
                pose.translate(x, y, z);
                pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(Mth.lerp(f.partial, l.pry, l.ry)));
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(Mth.lerp(f.partial, l.prx, l.rx)));
                cube(out, pose.last(), size, size * 0.8F, size * 0.9F, l);
                pose.popPose();
            }
        }
    }

    private static void cube(VertexConsumer out, PoseStack.Pose pose, float w, float h, float d, Lump l) {
        float u0 = l.sprite.getU(l.u);
        float v0 = l.sprite.getV(l.v);
        float u1 = l.sprite.getU(l.u + 0.28F);
        float v1 = l.sprite.getV(l.v + 0.28F);
        Boxes.box(out, pose, -w, -h, -d, w, h, d, u0, v0, u1, v1, 0xFF000000 | l.tint, l.light == 0 ? 0xF000B0 : l.light, OverlayTexture.NO_OVERLAY);
    }
}
