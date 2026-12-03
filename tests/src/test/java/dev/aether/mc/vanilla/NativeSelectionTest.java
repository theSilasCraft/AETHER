package dev.aether.mc.vanilla;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Protects the classifier choice that made the 1.21.1 native archives load at all. */
class NativeSelectionTest {

    @Test
    void picksAppleSiliconArchives() {
        assertEquals("natives-macos-arm64", VanillaInstaller.nativesClassifier("osx", "arm64"));
        assertTrue(VanillaInstaller.nativesCompatible("natives-macos-arm64", "osx", "arm64"));
        assertFalse(VanillaInstaller.nativesCompatible("natives-macos", "osx", "arm64"));
        assertFalse(VanillaInstaller.nativesCompatible("natives-macos-patch", "osx", "arm64"));
    }

    @Test
    void picksIntelMacArchives() {
        assertEquals("natives-macos", VanillaInstaller.nativesClassifier("osx", "x86_64"));
        assertTrue(VanillaInstaller.nativesCompatible("natives-macos", "osx", "x86_64"));
        assertTrue(VanillaInstaller.nativesCompatible("natives-macos-patch", "osx", "x86_64"));
        assertFalse(VanillaInstaller.nativesCompatible("natives-macos-arm64", "osx", "x86_64"));
    }

    @Test
    void picksWindowsAndLinuxArchives() {
        assertEquals("natives-windows", VanillaInstaller.nativesClassifier("windows", "x86_64"));
        assertEquals("natives-windows-arm64", VanillaInstaller.nativesClassifier("windows", "arm64"));
        assertEquals("natives-windows-x86", VanillaInstaller.nativesClassifier("windows", "x86"));
        assertEquals("natives-linux", VanillaInstaller.nativesClassifier("linux", "x86_64"));
        // The plain classifier is the documented fallback for 32-bit x86 (Mojang publishes
        // no 32-bit Linux build for modern versions), while ARM32 keeps its own classifier.
        assertEquals("natives-linux", VanillaInstaller.nativesClassifier("linux", "x86"));
        assertEquals("natives-linux-arm32", VanillaInstaller.nativesClassifier("linux", "arm32"));
        assertTrue(VanillaInstaller.nativesCompatible("natives-linux-arm32", "linux", "arm32"));
        assertFalse(VanillaInstaller.nativesCompatible("natives-linux-arm32", "linux", "x86_64"));
        assertEquals("natives-linux-arm64", VanillaInstaller.nativesClassifier("linux", "arm64"));
    }

    @Test
    void readsClassifiersFromMavenCoordinates() {
        assertEquals("natives-macos-arm64",
                VanillaInstaller.mavenClassifier("org.lwjgl:lwjgl:3.3.3:natives-macos-arm64"));
        assertEquals("", VanillaInstaller.mavenClassifier("com.google.code.gson:gson:2.10.1"));
        assertEquals("", VanillaInstaller.mavenClassifier("org.lwjgl:lwjgl:3.3.3@jar"));
    }
}
