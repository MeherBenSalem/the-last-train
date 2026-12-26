package com.thelasttrain.testing.crew;

import com.thelasttrain.LastTrain;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.io.IOException;
import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Measures the server once a second into perf_server.csv, and every player's traffic into perf_net.csv. The bytes are counted on the
 * socket, after compression, so they are what a connection really carries. Tools: tools/qa/perf.py.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class Meter {
    private static final class Traffic extends ChannelDuplexHandler {
        final LongAdder in = new LongAdder();
        final LongAdder out = new LongAdder();

        @Override
        public void channelRead(ChannelHandlerContext c, Object msg) throws Exception {
            if (msg instanceof ByteBuf b) {
                in.add(b.readableBytes());
            }
            super.channelRead(c, msg);
        }

        @Override
        public void write(ChannelHandlerContext c, Object msg, ChannelPromise p) throws Exception {
            if (msg instanceof ByteBuf b) {
                out.add(b.readableBytes());
            }
            super.write(c, msg, p);
        }
    }

    private static final Map<String, Traffic> TRAFFIC = new ConcurrentHashMap<>();
    private static final double[] TICKS = new double[4000];
    private static int count;
    private static long tickStart;
    private static long secondStart;
    private static PrintWriter perf;
    private static PrintWriter net;

    private Meter() {}

    /** Heap still in use after the last collection of the old generation; the honest number for spotting leaks. 0 before the first. */
    private static long heldAfterCollection() {
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() == MemoryType.HEAP && pool.getName().contains("Old") && pool.getCollectionUsage() != null) {
                return pool.getCollectionUsage().getUsed();
            }
        }
        return 0;
    }

    /** How busy the whole computer is, in percent. Near 100, slow ticks say little about the game. */
    private static double machineLoad() {
        return ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os ? Math.max(0, os.getCpuLoad() * 100) : 0;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void before(ServerTickEvent.Pre event) {
        tickStart = System.nanoTime();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void after(ServerTickEvent.Post event) throws IOException {
        if (!TestMode.METER) {
            return;
        }
        long now = System.nanoTime();
        if (perf == null) {
            perf = new PrintWriter(Files.newBufferedWriter(Path.of("perf_server.csv")), true);
            perf.println("ms,tps,mspt_mean,mspt_p95,mspt_max,heap_mb,held_mb,entities,chunks,players,rate,machine");
            net = new PrintWriter(Files.newBufferedWriter(Path.of("perf_net.csv")), true);
            net.println("ms,player,to_client_bytes,to_server_bytes");
            secondStart = now;
        }
        if (count < TICKS.length) {
            TICKS[count++] = (now - tickStart) / 1.0E6;
        }
        if (now - secondStart < 1_000_000_000L) {
            return;
        }
        double[] t = Arrays.copyOf(TICKS, count);
        Arrays.sort(t);
        int entities = 0;
        int chunks = 0;
        for (ServerLevel l : event.getServer().getAllLevels()) {
            for (var ignored : l.getAllEntities()) {
                entities++;
            }
            chunks += l.getChunkSource().getLoadedChunksCount();
        }
        Runtime rt = Runtime.getRuntime();
        long ms = System.currentTimeMillis();
        perf.printf(Locale.ROOT, "%d,%.2f,%.2f,%.2f,%.2f,%d,%d,%d,%d,%d,%.0f,%.0f%n", ms, count * 1.0E9 / (now - secondStart), Arrays.stream(t).average().orElse(0),
            t[(int) (t.length * 0.95)], t[t.length - 1], (rt.totalMemory() - rt.freeMemory()) >> 20, heldAfterCollection() >> 20, entities, chunks,
            event.getServer().getPlayerCount(), event.getServer().tickRateManager().tickrate(), machineLoad());
        TRAFFIC.forEach((name, tr) -> net.printf(Locale.ROOT, "%d,%s,%d,%d%n", ms, name, tr.out.sumThenReset(), tr.in.sumThenReset()));
        count = 0;
        secondStart = now;
    }

    @SubscribeEvent
    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (TestMode.METER && event.getEntity() instanceof ServerPlayer p) {
            Traffic t = new Traffic();
            TRAFFIC.put(p.getScoreboardName(), t);
            var channel = p.connection.getConnection().channel();
            channel.eventLoop().execute(() -> channel.pipeline().addFirst("lasttrain_meter", t));
        }
    }

    @SubscribeEvent
    static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        TRAFFIC.remove(event.getEntity().getScoreboardName());
    }
}
