package dev.aether.mc.vanilla;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import dev.aether.core.AetherPaths;
import dev.aether.core.Log;
import dev.aether.mc.version.JavaRuntime;

/**
 * Runs a Forge/NeoForge installer jar in headless {@code --installClient} mode. The installer
 * downloads its own libraries; failures are surfaced verbatim so the user can act on them.
 */
public final class InstallerRunner {

    private InstallerRunner() {
    }

    public static String run(Path installerJar, JavaRuntime.Runtime java, Consumer<String> output) {
        if (!Files.isRegularFile(installerJar)) {
            throw new InstallException("Installer jar is missing: " + installerJar.getFileName());
        }
        if (java == null) throw new InstallException("A Java runtime is required to run the loader installer");
        Path target = AetherPaths.shared();
        try {
            Files.createDirectories(target);
        } catch (IOException e) {
            throw new InstallException("Cannot create the shared directory", e);
        }
        List<String> command = List.of(java.path(), "-jar", installerJar.toAbsolutePath().toString(),
                "--installClient", target.toAbsolutePath().toString());
        Log.info("Running loader installer: " + String.join(" ", command));
        try {
            Process process = new ProcessBuilder(command)
                    .directory(target.toFile())
                    .redirectErrorStream(true)
                    .start();
            StringBuilder transcript = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(),
                    StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    transcript.append(line).append('\n');
                    if (output != null) output.accept(line);
                    Log.info("[installer] " + line);
                }
            }
            if (!process.waitFor(15, TimeUnit.MINUTES)) {
                process.destroyForcibly();
                throw new InstallException("The loader installer timed out after 15 minutes");
            }
            int code = process.exitValue();
            if (code != 0) {
                String tail = transcript.length() > 1200
                        ? transcript.substring(transcript.length() - 1200) : transcript.toString();
                throw new InstallException("The loader installer failed (exit " + code + "): " + tail.strip());
            }
            return transcript.toString();
        } catch (IOException e) {
            throw new InstallException("Could not start the loader installer: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InstallException("Loader installation interrupted", e);
        }
    }

    /** Finds the freshly installed profile whose id contains the supplied token. */
    public static String findProfileId(String token) {
        Path versions = AetherPaths.versions();
        try (var stream = Files.list(versions)) {
            return stream.filter(Files::isDirectory)
                    .map(path -> path.getFileName().toString())
                    .filter(name -> name.equalsIgnoreCase(token) || name.startsWith(token + "-"))
                    .sorted(java.util.Comparator.comparingInt(String::length))
                    .findFirst()
                    .orElse(token);
        } catch (IOException e) {
            return token;
        }
    }
}
