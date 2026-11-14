package eu.artofcoding.erechnung;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocsRenderTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Markdown links, code, and lists stay in the rendered HTML")
    void should_keep_markdown_links_when_docs_are_rendered() throws Exception {
        var source = tempDir.resolve("docs");
        var output = tempDir.resolve("html");
        Files.createDirectories(source);
        Files.writeString(source.resolve("index.md"), """
                # Guide

                See [pipeline-rules.md](pipeline-rules.md) and `make test`.

                - Parent
                    - Child

                1. First
                2. Second

                External: [site](https://example.com/readme.md)
                """);

        var process = new ProcessBuilder(
                "python3",
                root().resolve("scripts/render-docs.py").toString(),
                source.toString(),
                output.toString())
                .redirectErrorStream(true)
                .start();
        var log = new String(process.getInputStream().readAllBytes());
        assertEquals(0, process.waitFor(), log);

        var html = Files.readString(output.resolve("index.html"));
        assertTrue(html.contains("<a href=\"pipeline-rules.html\">pipeline-rules.md</a>"), html);
        assertTrue(html.contains("<code>make test</code>"), html);
        assertTrue(html.contains("<li>Parent</li>"), html);
        assertTrue(html.contains("<li>Child</li>"), html);
        assertTrue(html.contains("<ol>"), html);
        assertTrue(html.contains("<li>First</li>"), html);
        assertTrue(html.contains("<li>Second</li>"), html);
        assertTrue(html.contains("<a href=\"https://example.com/readme.md\">site</a>"), html);
    }

    private static Path root() {
        var dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve(".github"))) {
            dir = dir.getParent();
        }
        if (dir == null) {
            throw new IllegalStateException("repository root not found from " + Path.of("").toAbsolutePath());
        }
        return dir;
    }

}
