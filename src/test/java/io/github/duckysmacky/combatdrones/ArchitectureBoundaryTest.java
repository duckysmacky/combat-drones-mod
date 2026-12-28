package io.github.duckysmacky.combatdrones;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Enforces package boundaries between pure-Java logic, common/server, and client code. */
class ArchitectureBoundaryTest {
    private static final Path MAIN_ROOT = Paths.get("src/main/java/io/github/duckysmacky/combatdrones");

    @Test
    void physicsAndRulesHaveNoMinecraftImports() throws IOException {
        List<String> violations = new ArrayList<>();
        for (String sub : new String[]{"common/physics", "common/rules"}) {
            scan(MAIN_ROOT.resolve(sub), new String[]{"import net.minecraft.", "import net.minecraftforge."}, violations);
        }
        assertTrue(violations.isEmpty(), "Minecraft imports in pure-Java packages:\n" + String.join("\n", violations));
    }

    @Test
    void commonAndServerNeverImportClient() throws IOException {
        List<String> violations = new ArrayList<>();
        for (String sub : new String[]{"common", "server"}) {
            scan(MAIN_ROOT.resolve(sub), new String[]{"import io.github.duckysmacky.combatdrones.client."}, violations);
        }
        assertTrue(violations.isEmpty(), "Client imports in common/server:\n" + String.join("\n", violations));
    }

    private static void scan(Path dir, String[] forbidden, List<String> violations) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> files = Files.walk(dir)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toArray(Path[]::new)) {
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i).trim();
                    for (String prefix : forbidden) {
                        if (line.startsWith(prefix)) {
                            violations.add(MAIN_ROOT.relativize(file) + ":" + (i + 1) + " " + line);
                        }
                    }
                }
            }
        }
    }
}
