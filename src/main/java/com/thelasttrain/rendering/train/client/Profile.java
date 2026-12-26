package com.thelasttrain.rendering.train.client;

import com.thelasttrain.LastTrain;
import java.util.Locale;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

/** Frame cost of this renderer, logged every five seconds with -Dlasttrain.trainart.profile=true. */
final class Profile {
    static final int PREPARE = 0;
    static final int SOLID = 1;
    static final int GLASS = 2;
    static final int TRACK = 3;
    private static final boolean ON = Boolean.getBoolean("lasttrain.trainart.profile");
    private static final String[] NAMES = {"prepare", "solid", "glass", "track"};
    private static final long[] CPU = new long[4];
    private static final long[] GPU = new long[4];
    /** Pairs of GPU time stamps that wait for their result. */
    private static final int[][] QUERIES = new int[256][];
    private static int head;
    private static int tail;
    private static int frames;
    private static long since;

    private Profile() {}

    static long start() {
        if (!ON) {
            return 0;
        }
        if (head - tail < QUERIES.length) {
            int i = head % QUERIES.length;
            if (QUERIES[i] == null) {
                QUERIES[i] = new int[] {GL15.glGenQueries(), GL15.glGenQueries(), 0};
            }
            GL33.glQueryCounter(QUERIES[i][0], GL33.GL_TIMESTAMP);
        }
        return System.nanoTime();
    }

    static void stop(int part, long start) {
        if (!ON) {
            return;
        }
        CPU[part] += System.nanoTime() - start;
        if (head - tail < QUERIES.length) {
            int[] q = QUERIES[head % QUERIES.length];
            q[2] = part;
            GL33.glQueryCounter(q[1], GL33.GL_TIMESTAMP);
            head++;
        }
        while (tail < head && GL15.glGetQueryObjecti(QUERIES[tail % QUERIES.length][1], GL15.GL_QUERY_RESULT_AVAILABLE) != 0) {
            int[] q = QUERIES[tail % QUERIES.length];
            GPU[q[2]] += GL33.glGetQueryObjectui64(q[1], GL15.GL_QUERY_RESULT) - GL33.glGetQueryObjectui64(q[0], GL15.GL_QUERY_RESULT);
            tail++;
        }
    }

    static void frame() {
        if (!ON) {
            return;
        }
        frames++;
        long t = System.nanoTime();
        if (t - since < 5_000_000_000L) {
            return;
        }
        if (since != 0) {
            StringBuilder s = new StringBuilder();
            double cpu = 0;
            double gpu = 0;
            for (int i = 0; i < NAMES.length; i++) {
                double c = CPU[i] / 1e6 / frames;
                double g = GPU[i] / 1e6 / frames;
                cpu += c;
                gpu += g;
                s.append(String.format(Locale.ROOT, " %s %.3f/%.3f", NAMES[i], c, g));
            }
            LastTrain.LOG.info("TRAINART cost per frame over {} frames, ms cpu/gpu:{} total {}", frames, s, String.format(Locale.ROOT, "%.3f/%.3f", cpu, gpu));
        }
        java.util.Arrays.fill(CPU, 0);
        java.util.Arrays.fill(GPU, 0);
        frames = 0;
        since = t;
    }
}
