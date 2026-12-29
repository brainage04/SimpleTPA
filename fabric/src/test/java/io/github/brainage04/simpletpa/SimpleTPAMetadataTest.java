package io.github.brainage04.simpletpa;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.ModDependency;
import org.junit.jupiter.api.Test;

class SimpleTPAMetadataTest {
    @Test
    void brainageLibDependencyStopsBelowTheNextMajorVersion() throws Exception {
        final ModDependency brainageLib =
                simpleTpa().getMetadata().getDependencies().stream()
                        .filter(dependency -> dependency.getKind() == ModDependency.Kind.DEPENDS)
                        .filter(dependency -> dependency.getModId().equals("brainagelib"))
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        new AssertionError(
                                                "SimpleTPA does not depend on BrainageLib."));
        final Version built =
                FabricLoader.getInstance()
                        .getModContainer("brainagelib")
                        .orElseThrow()
                        .getMetadata()
                        .getVersion();

        assertAll(
                () -> assertTrue(brainageLib.matches(built)),
                () -> assertFalse(brainageLib.matches(Version.parse("2.0.0"))),
                () -> assertFalse(brainageLib.matches(Version.parse("3.3.0"))),
                () -> assertFalse(brainageLib.matches(Version.parse("4.0.0"))));
    }

    private static ModContainer simpleTpa() {
        return FabricLoader.getInstance()
                .getModContainer(SimpleTPA.MOD_ID)
                .orElseThrow(
                        () -> new AssertionError("Expected SimpleTPA to be loaded for tests."));
    }
}
