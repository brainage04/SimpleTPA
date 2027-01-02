package io.github.brainage04.simpletpa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.brainage04.simpletpa.config.EnumReloadResult;
import io.github.brainage04.simpletpa.config.SimpleTPAConfigManager;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SimpleTPAConfigManagerTest {
    @TempDir Path directory;

    private Path file() {
        return this.directory.resolve(SimpleTPAConfigManager.FILE_NAME);
    }

    @Test
    void missingFileIsCreatedWithTheDefaults() throws IOException {
        SimpleTPAConfigManager.initialize(this.directory);

        assertTrue(SimpleTPAConfigManager.autoAccept());
        assertTrue(Files.readString(this.file()).contains("\"auto_accept\": true"));
    }

    @Test
    void changeIsSavedAndSurvivesAReload() throws IOException {
        SimpleTPAConfigManager.initialize(this.directory);

        assertTrue(SimpleTPAConfigManager.setAutoAccept(false));
        SimpleTPAConfigManager.initialize(this.directory);

        assertFalse(SimpleTPAConfigManager.autoAccept());
        assertTrue(Files.readString(this.file()).contains("\"auto_accept\": false"));
    }

    @Test
    void settingLeftOutOfTheFileKeepsItsDefault() throws IOException {
        Files.writeString(this.file(), "{}");
        SimpleTPAConfigManager.initialize(this.directory);

        assertTrue(SimpleTPAConfigManager.autoAccept());
    }

    @Test
    void resetAndLandingChecksAreIndependentAcrossUpgradesAndReloads() throws IOException {
        Files.writeString(this.file(), "{\"auto_accept\": false}");
        SimpleTPAConfigManager.initialize(this.directory);
        assertTrue(SimpleTPAConfigManager.config().resetFall());
        assertTrue(SimpleTPAConfigManager.config().landingChecks());

        Files.writeString(this.file(), "{\"reset_fall\": false}");
        assertEquals(EnumReloadResult.LOADED, SimpleTPAConfigManager.reload());
        assertFalse(SimpleTPAConfigManager.config().resetFall());
        assertTrue(SimpleTPAConfigManager.config().landingChecks());

        Files.writeString(this.file(), "{\"landing_checks\": false}");
        assertEquals(EnumReloadResult.LOADED, SimpleTPAConfigManager.reload());
        assertTrue(SimpleTPAConfigManager.config().resetFall());
        assertFalse(SimpleTPAConfigManager.config().landingChecks());
    }

    @Test
    void invalidFilesAreRejectedAndKeepTheCurrentValue() throws IOException {
        SimpleTPAConfigManager.initialize(this.directory);
        SimpleTPAConfigManager.setAutoAccept(false);

        for (String invalid :
                new String[] {
                    "{broken",
                    "",
                    "[]",
                    "null",
                    "{\"auto_accept\": \"maybe\"}",
                    "{\"auto_accept\": 1}",
                    "{\"auto_accept\": null}",
                    "{\"reset_fall\": \"false\"}",
                    "{\"landing_checks\": null}"
                }) {
            Files.writeString(this.file(), invalid);

            assertEquals(EnumReloadResult.FAILED, SimpleTPAConfigManager.reload(), invalid);
            assertFalse(SimpleTPAConfigManager.autoAccept(), invalid);
        }
    }

    @Test
    void fileThatFailedToLoadIsNotOverwrittenUntilAReloadSucceeds() throws IOException {
        SimpleTPAConfigManager.initialize(this.directory);
        Files.writeString(this.file(), "{broken");
        assertEquals(EnumReloadResult.FAILED, SimpleTPAConfigManager.reload());

        assertFalse(SimpleTPAConfigManager.setAutoAccept(false));
        assertFalse(SimpleTPAConfigManager.autoAccept(), "The change applies for the session");
        assertEquals("{broken", Files.readString(this.file()));

        Files.writeString(this.file(), "{\"auto_accept\": true}");
        assertEquals(EnumReloadResult.LOADED, SimpleTPAConfigManager.reload());
        assertTrue(SimpleTPAConfigManager.setAutoAccept(false));
    }

    @Test
    void reloadRecreatesAMissingFileWithTheDefaults() throws IOException {
        SimpleTPAConfigManager.initialize(this.directory);
        SimpleTPAConfigManager.setAutoAccept(false);
        Files.delete(this.file());

        assertEquals(EnumReloadResult.RECREATED, SimpleTPAConfigManager.reload());
        assertTrue(SimpleTPAConfigManager.autoAccept());
        assertTrue(Files.readString(this.file()).contains("\"auto_accept\": true"));
    }

    @Test
    void missingFileThatCannotBeRecreatedKeepsTheCurrentValue() throws IOException {
        final Path configDirectory = this.directory.resolve("config");
        Files.createDirectory(configDirectory);
        SimpleTPAConfigManager.initialize(configDirectory);
        assertTrue(SimpleTPAConfigManager.setAutoAccept(false));

        Files.delete(configDirectory.resolve(SimpleTPAConfigManager.FILE_NAME));
        Files.delete(configDirectory);
        Files.writeString(configDirectory, "not a directory");

        assertEquals(EnumReloadResult.FAILED, SimpleTPAConfigManager.reload());
        assertFalse(SimpleTPAConfigManager.autoAccept());
    }
}
