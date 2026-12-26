package com.thelasttrain.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.thelasttrain.missions.engine.Chapter;
import com.thelasttrain.missions.engine.ChapterParser;
import com.thelasttrain.missions.engine.ChapterSimulator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * Lets missions' simulator play all chapters with hurried, slow, thorough and careless crews. It shows that the rules of the chapters cannot
 * stop a crew; whether the game carries the rules out is for the sessions in tools/qa/crew.
 */
class ChapterSimulationTest {
    @Test
    void noCrewGetsStuck() throws Exception {
        Map<Integer, Chapter> chapters = new TreeMap<>();
        for (int n = 1; n <= 8; n++) {
            Path f = Project.DATA.resolve(String.format(Locale.ROOT, "chapters/ch%02d.json", n));
            Project.delivered(Files.exists(f), "chapter " + n);
            chapters.put(n, ChapterParser.parse("chapter " + n, Project.json(f)));
        }
        ChapterSimulator.Outcome o = ChapterSimulator.simulate(chapters, 6);
        ChapterSimulator.report(o).forEach(System.out::println);
        assertFalse(o.adventures().isEmpty(), "nothing was simulated");
        List<String> stuck = o.failures().stream().map(r -> "chapter " + r.chapter() + ", " + r.style() + " crew, seed " + r.seed() + ": " + r.problem()).toList();
        assertEquals(List.of(), stuck);
    }
}
