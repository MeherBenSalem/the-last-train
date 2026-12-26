package com.thelasttrain.testing.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.testing.crew.TestMode;
import com.thelasttrain.train.client.ClientTrain;
import java.io.IOException;
import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/**
 * Measures the client once a second into perf_client.csv. "frame" is the time from one frame to the next, so it includes a frame limit;
 * "work" is what the client itself spent on a frame, without waiting for the limiter or the display.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class ClientMeter {
    private static final double[] FRAME = new double[5000];
    private static final double[] WORK = new double[5000];
    private static int count;
    private static long began;
    private static long secondStart;
    private static PrintWriter out;

    private ClientMeter() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void before(RenderFrameEvent.Pre event) {
        if (!TestMode.METER) {
            return;
        }
        long now = System.nanoTime();
        if (began != 0 && count < FRAME.length) {
            FRAME[count] = (now - began) / 1.0E6;
        }
        began = now;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void after(RenderFrameEvent.Post event) throws IOException {
        Minecraft mc = Minecraft.getInstance();
        if (!TestMode.METER || mc.level == null) {
            count = 0;
            secondStart = 0;
            return;
        }
        long now = System.nanoTime();
        if (out == null) {
            out = new PrintWriter(Files.newBufferedWriter(Path.of("perf_client.csv")), true);
            out.println("ms,fps,frame_mean,frame_p95,frame_p99,frame_max,work_mean,work_p95,work_max,heap_mb,held_mb,entities,s");
        }
        if (secondStart == 0) {
            secondStart = now;
        }
        if (count < WORK.length) {
            WORK[count++] = (now - began) / 1.0E6;
        }
        if (now - secondStart < 1_000_000_000L) {
            return;
        }
        double[] f = Arrays.copyOf(FRAME, count);
        double[] w = Arrays.copyOf(WORK, count);
        Arrays.sort(f);
        Arrays.sort(w);
        ClientTrain t = ClientTrain.get();
        Runtime rt = Runtime.getRuntime();
        out.printf(Locale.ROOT, "%d,%.1f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%d,%d,%d,%.1f%n", System.currentTimeMillis(), count * 1.0E9 / (now - secondStart),
            Arrays.stream(f).average().orElse(0), f[(int) (count * 0.95)], f[(int) (count * 0.99)], f[count - 1],
            Arrays.stream(w).average().orElse(0), w[(int) (count * 0.95)], w[count - 1],
            (rt.totalMemory() - rt.freeMemory()) >> 20, held() >> 20, mc.level.getEntityCount(), t == null ? -1 : t.s());
        count = 0;
        secondStart = now;
    }

    private static long held() {
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() == MemoryType.HEAP && pool.getName().contains("Old") && pool.getCollectionUsage() != null) {
                return pool.getCollectionUsage().getUsed();
            }
        }
        return 0;
    }
}
