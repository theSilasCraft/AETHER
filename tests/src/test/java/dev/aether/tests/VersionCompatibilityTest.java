package dev.aether.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.aether.compat.CompatibilityMatrix;
import dev.aether.core.mc.LoaderType;
import dev.aether.core.util.MinecraftVersion;
import dev.aether.mc.version.JavaRuntime;

class VersionCompatibilityTest {

    private final CompatibilityMatrix matrix = new CompatibilityMatrix();

    @Test
    void ordersReleasesPreReleasesAndModernPatches() {
        assertTrue(MinecraftVersion.compare("1.7.10", "1.8.9") < 0);
        assertTrue(MinecraftVersion.compare("1.20.1", "1.20.4") < 0);
        assertTrue(MinecraftVersion.compare("1.21.5", "1.21.10") < 0);
        assertTrue(MinecraftVersion.compare("1.21.10", "1.21.11") < 0);
        assertTrue(MinecraftVersion.compare("1.20.5-pre2", "1.20.5") < 0);
        assertEquals(0, MinecraftVersion.compare("1.21", "1.21.0"));
        assertTrue(MinecraftVersion.isRelease("1.21.11"));
        assertFalse(MinecraftVersion.isRelease("24w14a"));
    }

    @Test
    void selectsTheDocumentedJavaRequirements() {
        assertEquals(8, JavaRuntime.requiredMajor("1.7.10"));
        assertEquals(8, JavaRuntime.requiredMajor("1.12.2"));
        assertEquals(8, JavaRuntime.requiredMajor("1.16.5"));
        assertEquals(16, JavaRuntime.requiredMajor("1.17"));
        assertEquals(17, JavaRuntime.requiredMajor("1.18.2"));
        assertEquals(17, JavaRuntime.requiredMajor("1.20.4"));
        assertEquals(21, JavaRuntime.requiredMajor("1.20.6"));
        assertEquals(21, JavaRuntime.requiredMajor("1.21.11"));
        assertEquals(21, JavaRuntime.requiredMajor("1.22"));
        assertEquals(0, JavaRuntime.parseMajor(""));
        assertEquals(21, JavaRuntime.parseMajor("21.0.2"));
        assertEquals(8, JavaRuntime.parseMajor("1.8.0_402"));
    }

    @Test
    void unknownVersionsAlsoFollowOfficialLoaderRanges() {
        CompatibilityMatrix matrix = new CompatibilityMatrix();
        assertEquals(CompatibilityMatrix.Status.UNSUPPORTED, matrix.launcher("1.13.2", LoaderType.FABRIC));
        assertEquals(CompatibilityMatrix.Status.SUPPORTED, matrix.launcher("1.14", LoaderType.FABRIC));
        assertEquals(CompatibilityMatrix.Status.UNSUPPORTED, matrix.launcher("1.18.1", LoaderType.QUILT));
        assertEquals(CompatibilityMatrix.Status.UNSUPPORTED, matrix.launcher("1.20.1", LoaderType.NEOFORGE));
    }

    @Test
    void compatibilityMatrixDoesNotOverclaimLoaders() {
        assertEquals(CompatibilityMatrix.Status.UNSUPPORTED, matrix.launcher("1.7.10", LoaderType.FABRIC));
        assertEquals(CompatibilityMatrix.Status.UNSUPPORTED, matrix.launcher("1.12.2", LoaderType.QUILT));
        assertEquals(CompatibilityMatrix.Status.UNSUPPORTED, matrix.launcher("1.20.1", LoaderType.NEOFORGE));
        assertEquals(CompatibilityMatrix.Status.SUPPORTED, matrix.launcher("1.20.1", LoaderType.FABRIC));
        assertEquals(CompatibilityMatrix.Status.INSTALLER, matrix.launcher("1.20.4", LoaderType.FORGE));
        assertEquals(CompatibilityMatrix.Status.INSTALLER, matrix.launcher("1.21.1", LoaderType.NEOFORGE));
        assertEquals(CompatibilityMatrix.Status.SUPPORTED, matrix.launcher("1.7.10", LoaderType.VANILLA));
    }

    @Test
    void inGameBridgeIsVerifiedOnlyForTheFabric1211Bridge() {
        for (CompatibilityMatrix.Entry entry : matrix.entries()) {
            CompatibilityMatrix.Status expected = "1.21.1".equals(entry.version())
                    ? CompatibilityMatrix.Status.VERIFIED : CompatibilityMatrix.Status.UNVERIFIED;
            assertEquals(expected, entry.inGame(), entry.version());
            assertEquals(expected, matrix.inGame(entry.version()));
        }
        assertEquals(CompatibilityMatrix.Status.VERIFIED, matrix.launcher("1.21.1", LoaderType.VANILLA));
        assertEquals(CompatibilityMatrix.Status.VERIFIED, matrix.launcher("1.21.1", LoaderType.FABRIC));
        assertEquals(CompatibilityMatrix.Status.SUPPORTED, matrix.launcher("1.21.1", LoaderType.QUILT));
        assertFalse(matrix.launchable("1.7.10", LoaderType.FABRIC));
    }

    @Test
    void coversEveryPriorityVersion() {
        String[] priority = {"1.7.10", "1.8.9", "1.12.2", "1.16.5", "1.18.2", "1.19.2", "1.20.1",
                "1.20.4", "1.20.6", "1.21", "1.21.1", "1.21.4", "1.21.5", "1.21.8", "1.21.10", "1.21.11"};
        assertEquals(priority.length, matrix.priorities().size());
        for (String version : priority) assertTrue(matrix.isPriority(version), version);
        assertEquals(4, matrix.javaEightVersions().size());
    }
}
