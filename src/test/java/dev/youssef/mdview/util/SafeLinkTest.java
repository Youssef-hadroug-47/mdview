package dev.youssef.mdview.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SafeLinkTest {
    @TempDir
    Path tempDir;

    @Test
    void allowsWebAndMailSchemes() {
        assertThat(SafeLink.parse("https://example.com")).isNotNull();
        assertThat(SafeLink.parse("HTTP://example.com")).isNotNull();
        assertThat(SafeLink.parse("  mailto:a@b.test  ")).isNotNull();
    }

    @Test
    void rejectsLocalAndActiveSchemes() {
        assertThat(SafeLink.parse("file:///tmp/secret")).isNull();
        assertThat(SafeLink.parse("javascript:alert(1)")).isNull();
        assertThat(SafeLink.parse("data:text/html,x")).isNull();
        assertThat(SafeLink.parse("relative/path")).isNull();
        assertThat(SafeLink.parse("C:\\Windows")).isNull();
        assertThat(SafeLink.parse("")).isNull();
        assertThat(SafeLink.parse(null)).isNull();
    }

    @Test
    void resolvesRelativeFilesAgainstSourceDirectory() throws Exception {
        Path source = Files.writeString(tempDir.resolve("readme.md"), "source");
        Path page = Files.writeString(tempDir.resolve("page.md"), "page");
        Path nested = Files.createDirectories(tempDir.resolve("docs"));
        Path nestedPage = Files.writeString(nested.resolve("my page.md"), "nested");

        assertThat(SafeLink.resolveLocal("page.md", source)).isEqualTo(page.toRealPath());
        assertThat(SafeLink.resolveLocal("./page.md#section", source)).isEqualTo(page.toRealPath());
        assertThat(SafeLink.resolveLocal("docs/my%20page.md", source)).isEqualTo(nestedPage.toRealPath());
    }

    @Test
    void rejectsLocalPathsOutsideSourceDirectory() throws Exception {
        Path nested = Files.createDirectories(tempDir.resolve("nested"));
        Path source = Files.writeString(nested.resolve("readme.md"), "source");
        Files.writeString(tempDir.resolve("outside.md"), "outside");
        Files.writeString(nested.resolve("inside.md"), "inside");

        assertThat(SafeLink.resolveLocal("inside.md", source)).isNotNull();
        assertThat(SafeLink.resolveLocal("../outside.md", source)).isNull();
        assertThat(SafeLink.resolveLocal("/etc/passwd", source)).isNull();
        assertThat(SafeLink.resolveLocal("missing.md", source)).isNull();
        assertThat(SafeLink.resolveLocal("https://example.com", source)).isNull();
        assertThat(SafeLink.resolveLocal("file:///tmp/x", source)).isNull();
        assertThat(SafeLink.resolveLocal("#section", source)).isNull();
        assertThat(SafeLink.resolveLocal("inside.md", null)).isNull();
    }

    @Test
    void rejectsSymlinksThatEscapeSourceDirectory() throws Exception {
        Path source = Files.writeString(tempDir.resolve("readme.md"), "source");
        Path outside = Files.writeString(tempDir.getParent().resolve("outside-" + System.nanoTime() + ".md"), "outside");
        Path link = tempDir.resolve("link.md");
        Files.createSymbolicLink(link, outside);

        assertThat(SafeLink.resolveLocal("link.md", source)).isNull();
        Files.deleteIfExists(outside);
    }
}
