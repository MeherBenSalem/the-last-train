package com.thelasttrain.missions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thelasttrain.director.Pacing;
import com.thelasttrain.narrative.RadioLine;
import com.thelasttrain.narrative.RadioLines;
import com.thelasttrain.narrative.RadioQueue;
import com.thelasttrain.persistence.CheckpointFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The parts of the adventure that work without a server: pacing, the radio queue and the checkpoint files. */
class MissionPartsTest {
    private static final int RECOVERY = 25;

    private static Pacing.Crew crew(int down, double health, int hostiles, boolean sequence) {
        return new Pacing.Crew(4, down, health, 1, 1, hostiles, sequence, 0);
    }

    private static void run(Pacing p, Pacing.Crew crew, int seconds) {
        for (int i = 0; i < seconds; i++) {
            p.update(1, crew, RECOVERY);
        }
    }

    @Test
    void aSiegeIsFollowedByRecovery() {
        Pacing p = new Pacing();
        run(p, crew(0, 1, 0, false), 60);
        assertEquals(Pacing.Phase.CALM, p.phase());
        assertTrue(p.mayFight(crew(0, 1, 0, false), 40));

        Pacing.Crew siege = crew(0, 0.7, 10, true);
        for (int i = 0; i < 90; i++) {
            p.hurt(0.05);
            p.update(1, siege, RECOVERY);
        }
        assertEquals(Pacing.Phase.PEAK, p.phase());
        assertFalse(p.mayFight(siege, 0), "nothing unscripted during a sequence");

        Pacing.Crew after = crew(0, 0.8, 0, false);
        int recovery = 0;
        int firstFight = -1;
        for (int i = 0; i < 200; i++) {
            p.update(1, after, RECOVERY);
            recovery += p.phase() == Pacing.Phase.RECOVERY ? 1 : 0;
            firstFight = firstFight < 0 && p.mayFight(after, 40) ? i : firstFight;
        }
        assertTrue(recovery >= RECOVERY, "seconds of recovery: " + recovery);
        assertTrue(firstFight >= RECOVERY + 40, "next fight after " + firstFight + " s");
    }

    @Test
    void aWeakCrewIsNotKeptWaitingForEver() {
        Pacing p = new Pacing();
        run(p, crew(0, 0.7, 10, true), 40);
        run(p, crew(0, 0.3, 0, false), 120);
        assertEquals(Pacing.Phase.CALM, p.phase());
    }

    @Test
    void adaptationStaysWithinItsLimits() {
        Random r = new Random(1);
        Pacing p = new Pacing();
        for (int i = 0; i < 100000; i++) {
            Pacing.Crew c = new Pacing.Crew(r.nextInt(6), r.nextInt(5), r.nextDouble(), r.nextDouble(), r.nextDouble() * 6, r.nextInt(30), r.nextInt(5) == 0, r.nextInt(12));
            switch (r.nextInt(6)) {
                case 0 -> p.hurt(r.nextDouble());
                case 1 -> p.down();
                case 2 -> p.kill();
                case 3 -> p.trainHit(r.nextDouble() * 3);
                default -> { }
            }
            p.update(r.nextDouble() * 2, c, RECOVERY);
            assertTrue(p.intensity() >= 0 && p.intensity() <= 1, "intensity " + p.intensity());
            assertTrue(p.waveScale(c) >= 0.5 && p.waveScale(c) <= 1.2, "wave scale " + p.waveScale(c));
        }
    }

    @Test
    void theRadioNeverTalksOverItself() {
        List<String> sent = new ArrayList<>();
        long[] now = {0};
        long[] free = {0};
        RadioQueue q = new RadioQueue(x -> {
            assertTrue(x.line().isEmpty() || now[0] >= free[0], x.line() + " cuts into the line before it");
            sent.add(x.line());
            free[0] = now[0] + x.ticks();
        });
        List<String> story = RadioLines.all().stream().map(RadioLine::id).filter(l -> !l.startsWith("any_") && !l.endsWith("_hint")).toList();
        q.play(story.get(0), false);
        q.play("any_quiet", true); // a reminder has to give way
        q.play(story.get(1), false);
        assertFalse(q.play(story.get(0), false), "a story line plays once");
        for (; now[0] < 2400; now[0]++) {
            q.tick();
        }
        assertEquals(story.subList(0, 2), sent);
        assertFalse(q.play("nonsense", true));
        for (int i = 0; i < 20; i++) {
            q.play(story.get(i + 2), false);
        }
        for (; now[0] < 9000; now[0]++) {
            q.tick();
        }
        assertTrue(sent.size() < 22, "lines that come far too late are left out");
        q.reset(Set.of("x"));
        assertEquals(Set.of("x"), q.heard());
    }

    private static CompoundTag numbered(int n) {
        CompoundTag c = new CompoundTag();
        c.putInt("n", n);
        return c;
    }

    @Test
    void aDamagedCheckpointFallsBackOnTheOneBefore(@TempDir Path dir) throws IOException {
        CheckpointFiles f = new CheckpointFiles(dir, Runnable::run);
        f.write(numbered(1), "latest");
        f.write(numbered(2), "latest");
        f.flush();
        Path file = dir.resolve("latest.dat");
        byte[] whole = Files.readAllBytes(file);
        for (int cut = 0; cut < whole.length; cut++) {
            Files.write(file, Arrays.copyOf(whole, cut));
            assertEquals(1, f.read("latest").getInt("n"), "cut off after " + cut + " bytes");
        }
        for (int bit = 0; bit < whole.length * 8; bit++) {
            byte[] x = whole.clone();
            x[bit / 8] ^= (byte) (1 << bit % 8);
            Files.write(file, x);
            CompoundTag c = f.read("latest");
            assertNotNull(c, "bit " + bit);
            assertTrue(c.getInt("n") == 1 || c.getInt("n") == 2, "bit " + bit);
        }
        // A damaged file must not take the place of the good copy.
        f.write(numbered(3), "latest");
        f.flush();
        assertEquals(1, f.readPrevious("latest").getInt("n"));
        Files.write(file, new byte[9]);
        Files.write(dir.resolve("latest.prev.dat"), new byte[9]);
        assertNull(f.read("latest"));
        assertThrows(IllegalArgumentException.class, () -> f.read("../../elsewhere"));
    }
}
