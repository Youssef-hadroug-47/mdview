package dev.youssef.mdview.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ViewerConfigTest {
    @TempDir
    Path tempDir;

    @Test
    void loadsConfiguredValues() throws Exception {
        Path path = tempDir.resolve("config.properties");
        Files.writeString(path, """
                zoom = WIDE
                wrap = no
                mouse = off
                alt-screen = 0
                color = yes
                osc8 = off
                osc66 = off
                theme = LIGHT
                table-style = Heavy_Head
                fade = yes
                """);

        ViewerConfig.LoadResult result = ViewerConfig.loadDetailed(path);

        assertThat(result.warnings()).isEmpty();
        ViewerConfig config = result.config();
        assertThat(config.zoom()).isEqualTo("wide");
        assertThat(config.wrap()).isFalse();
        assertThat(config.mouse()).isFalse();
        assertThat(config.altScreen()).isFalse();
        assertThat(config.color()).isTrue();
        assertThat(config.osc8()).isFalse();
        assertThat(config.osc66()).isFalse();
        assertThat(config.theme()).isEqualTo("light");
        assertThat(config.tableStyle()).isEqualTo("heavy-head");
        assertThat(config.fade()).isTrue();
    }

    @Test
    void ignoresInvalidAndMissingValues() throws Exception {
        Path path = tempDir.resolve("config.properties");
        Files.writeString(path, """
                zoom = gigantic
                wrap = maybe
                theme = neon
                unknown = value
                """);

        ViewerConfig config = ViewerConfig.load(path);

        assertThat(config.zoom()).isNull();
        assertThat(config.wrap()).isNull();
        assertThat(config.mouse()).isNull();
        assertThat(ViewerConfig.load(tempDir.resolve("missing")).wrap()).isNull();
    }

    @Test
    void reportsInvalidAndUnknownEntries() throws Exception {
        Path path = tempDir.resolve("config.properties");
        Files.writeString(path, """
                zoom = gigantic
                wrap = maybe
                theme = neon
                unknown = value
                """);

        ViewerConfig.LoadResult result = ViewerConfig.loadDetailed(path);

        assertThat(result.config().zoom()).isNull();
        assertThat(result.config().wrap()).isNull();
        assertThat(result.config().theme()).isNull();
        assertThat(result.warnings()).containsExactly(
                "invalid value for theme: neon",
                "invalid value for wrap: maybe",
                "invalid value for zoom: gigantic",
                "unknown key: unknown");
    }

    @Test
    void defaultPathUsesConfigDirectory() {
        assertThat(ViewerConfig.defaultPath().toString()).endsWith("mdview/config.properties");
    }

    @Test
    void parsesBackgroundAndWarnsOnInvalidValue() throws Exception {
        Path path = tempDir.resolve("background.properties");
        Files.writeString(path, "background = #102030\n");
        assertThat(ViewerConfig.load(path).background()).isEqualTo("#102030");

        Path invalid = tempDir.resolve("invalid-background.properties");
        Files.writeString(invalid, "background = not-a-color\n");
        ViewerConfig.LoadResult result = ViewerConfig.loadDetailed(invalid);
        assertThat(result.config().background()).isNull();
        assertThat(result.warnings()).containsExactly("invalid value for background: not-a-color");
    }

    @Test
    void parsesWatchAndWarnsOnInvalidValue() throws Exception {
        Path path = tempDir.resolve("watch.properties");
        Files.writeString(path, "watch = off\n");
        ViewerConfig.LoadResult off = ViewerConfig.loadDetailed(path);
        assertThat(off.config().watch()).isFalse();
        assertThat(off.warnings()).isEmpty();

        Path invalid = tempDir.resolve("invalid-watch.properties");
        Files.writeString(invalid, "watch = sometimes\n");
        ViewerConfig.LoadResult result = ViewerConfig.loadDetailed(invalid);
        assertThat(result.config().watch()).isNull();
        assertThat(result.warnings()).containsExactly("invalid value for watch: sometimes");
    }

    @Test
    void warnsAboutUnknownTableStyle() throws Exception {
        Path path = tempDir.resolve("config.properties");
        Files.writeString(path, "table-style = fancy\n");

        ViewerConfig.LoadResult result = ViewerConfig.loadDetailed(path);

        assertThat(result.config().tableStyle()).isNull();
        assertThat(result.warnings()).singleElement().asString()
                .contains("table-style").contains("fancy").contains("rounded");
    }
}
