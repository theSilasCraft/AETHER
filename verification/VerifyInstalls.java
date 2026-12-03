package dev.aether.verify;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import dev.aether.core.json.Json;
import dev.aether.core.json.JsonFile;
import dev.aether.core.instance.Instance;
import dev.aether.core.mc.LoaderType;
import dev.aether.download.DownloadManager;
import dev.aether.mc.fabric.FabricAdapter;
import dev.aether.mc.vanilla.GameLauncher;
import dev.aether.mc.vanilla.InstallPlan;
import dev.aether.mc.vanilla.MojangService;
import dev.aether.mc.vanilla.VanillaInstaller;
import dev.aether.mc.version.JavaRuntime;
import dev.aether.net.Http;

/**
 * Drives the production installation and launch classes without the Swing shell. The Swing
 * window is not part of the install or launch path; this harness uses the same
 * VanillaInstaller, FabricAdapter and GameLauncher the launcher calls.
 *
 * <p>Each mode runs in isolation: a failure writes its own result and error evidence and
 * never prevents the other mode from being attempted.</p>
 */
public final class VerifyInstalls {

    private static final String MC = "1.21.1";
    private static final String FABRIC_LOADER = "0.20.1";
    private static final String WORLD = "AetherBridge";

    private VerifyInstalls() {
    }

    public static void main(String[] args) throws Exception {
        Path project = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        Path home = project.resolve("verification/home");
        Path evidence = project.resolve("verification/evidence");
        Path worldSource = project.resolve("verification/server").resolve(WORLD);
        Path modJar = project.resolve("bridge/fabric-1.21.1/build/libs/"
                + "aether-bridge-fabric-1.21.1-1.0.0.jar");
        if (!Files.isDirectory(worldSource)) throw new IllegalStateException("Missing test world: " + worldSource);
        if (!Files.isRegularFile(modJar)) throw new IllegalStateException("Missing bridge jar: " + modJar);

        System.setProperty("aether.home", home.toString());
        Files.createDirectories(evidence);
        JavaRuntime.Runtime java = JavaRuntime.probe(Path.of(System.getProperty("java.home"), "bin", "java"));
        if (java == null || java.major() < 21) throw new IllegalStateException("Java 21+ is required");

        Http http = Http.defaults();
        DownloadManager downloads = new DownloadManager(http, 8, 2);
        MojangService mojang = new MojangService(http);
        VanillaInstaller installer = new VanillaInstaller(mojang, downloads);
        GameLauncher launcher = new GameLauncher();

        try {
            Json vanilla = attempt("vanilla", evidence, () -> {
                Instance instance = prepare("verify-vanilla-1.21.1", "Verification Vanilla 1.21.1",
                        LoaderType.VANILLA, "", home, worldSource);
                return run("vanilla", instance, installer, launcher, java, evidence, false);
            });
            Json fabric = attempt("fabric", evidence, () -> {
                Instance instance = prepare("verify-fabric-1.21.1", "Verification Fabric 1.21.1",
                        LoaderType.FABRIC, FABRIC_LOADER, home, worldSource);
                new FabricAdapter(http).install(instance, FABRIC_LOADER, java);
                Path mods = instance.modsDir();
                Files.createDirectories(mods);
                Files.copy(modJar, mods.resolve(modJar.getFileName().toString()),
                        StandardCopyOption.REPLACE_EXISTING);
                Json result = run("fabric", instance, installer, launcher, java, evidence, true);
                return result.put("modJar", modJar.getFileName().toString())
                        .put("modJarBytes", Files.size(modJar))
                        .put("modJarSha256", sha256(modJar));
            });
            System.out.println("VANILLA=" + vanilla.write());
            System.out.println("FABRIC=" + fabric.write());
        } finally {
            downloads.close();
        }
    }

    /** Runs one mode and always leaves a result file, so one failure cannot hide the other. */
    private static Json attempt(String mode, Path evidence, Callable<Json> action) {
        try {
            Json result = action.call();
            Files.writeString(evidence.resolve(mode + "-result.json"), result.pretty(),
                    StandardCharsets.UTF_8);
            return result;
        } catch (Throwable t) {
            StringWriter trace = new StringWriter();
            t.printStackTrace(new PrintWriter(trace));
            System.out.println("[" + mode + "] FAILED\n" + trace);
            Json failure = Json.object()
                    .put("mode", mode)
                    .put("minecraft", MC)
                    .put("loader", mode)
                    .put("loaderVersion", mode.equals("fabric") ? FABRIC_LOADER : "")
                    .put("java", System.getProperty("java.version"))
                    .put("clientJar", false)
                    .put("profile", "")
                    .put("assets", 0)
                    .put("libraries", 0)
                    .put("nativeArchives", 0)
                    .put("nativesExtracted", 0)
                    .put("liblwjgl", false)
                    .put("classpathEntries", 0)
                    .put("installSucceeded", false)
                    .put("requestedWorld", WORLD)
                    .put("joinedWorld", false)
                    .put("sawAetherLog", false)
                    .put("sawMixinLog", false)
                    .put("sawFabricLoaderLog", false)
                    .put("sawCrashMarker", false)
                    .put("reportWritten", false)
                    .put("screenshot", false)
                    .put("stoppedByHarness", false)
                    .put("error", t.toString());
            try {
                Files.writeString(evidence.resolve(mode + "-result.json"), failure.pretty(),
                        StandardCharsets.UTF_8);
                Files.writeString(evidence.resolve(mode + "-error.txt"), trace.toString(),
                        StandardCharsets.UTF_8);
            } catch (IOException e) {
                System.out.println("[" + mode + "] could not write evidence: " + e);
            }
            return failure;
        }
    }

    private static Instance prepare(String id, String name, LoaderType loader, String loaderVersion,
                                    Path home, Path worldSource) throws IOException {
        Instance instance = new Instance(id, name, MC, loader);
        instance.loaderVersion = loaderVersion;
        instance.memoryMb = 2048;
        instance.jvmArgs = "-Daether.home=" + home;
        Path game = instance.gameDir();
        Files.createDirectories(game);
        Files.createDirectories(instance.modsDir());
        Files.createDirectories(instance.savesDir());
        Path target = instance.savesDir().resolve(WORLD);
        if (!Files.isDirectory(target)) copyDirectory(worldSource, target);
        Files.deleteIfExists(target.resolve("session.lock"));
        // A report left by an earlier run must never be mistaken for this run's proof.
        Files.deleteIfExists(instance.gameDir().resolve("aether-bridge-verification.json"));
        Files.deleteIfExists(instance.gameDir().resolve("screenshots").resolve("aether-bridge-proof.png"));
        // A fresh game directory would otherwise stop at the accessibility onboarding
        // screen instead of honouring quick play, and would pause when the window is not
        // focused (the harness never focuses it).
        Path options = instance.optionsFile();
        if (!Files.isRegularFile(options)) {
            Files.writeString(options, "onboardAccessibility:false\npauseOnLostFocus:false\ntutorialStep:none\n",
                    StandardCharsets.UTF_8);
        }
        return instance;
    }

    private static Json run(String mode, Instance instance, VanillaInstaller installer,
                            GameLauncher launcher, JavaRuntime.Runtime java, Path evidence,
                            boolean bridgeVerification) throws Exception {
        long started = System.currentTimeMillis();
        System.out.println("[" + mode + "] installing");
        VanillaInstaller.Result installed = installer.install(instance, (stage, done, total) ->
                System.out.println("[" + mode + "] install " + stage + " " + done + "/" + total));
        InstallPlan plan = installed.plan();
        System.out.println("[" + mode + "] installed " + plan.libraries.size() + " libraries, "
                + plan.natives.size() + " native archives, assets="
                + (plan.assetIndex == null ? 0 : plan.assetIndex.objects().size())
                + ", plan: " + installed.downloads() + " files / " + installed.bytes() + " bytes");

        Path log = evidence.resolve(mode + "-launch.log");
        BufferedWriter writer = Files.newBufferedWriter(log, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        AtomicBoolean joined = new AtomicBoolean();
        AtomicBoolean sawAether = new AtomicBoolean();
        AtomicBoolean sawMixin = new AtomicBoolean();
        AtomicBoolean sawLoader = new AtomicBoolean();
        AtomicBoolean sawCrash = new AtomicBoolean();
        AtomicLong joinedAt = new AtomicLong();
        final Object writeLock = new Object();

        String jvm = instance.jvmArgs + (bridgeVerification ? " -Daether.bridge.verify=true" : "");
        GameLauncher.Command command = launcher.build(instance, plan,
                GameLauncher.Credentials.offline("AetherVerify"), java, jvm,
                "--quickPlaySingleplayer " + WORLD);
        System.out.println("[" + mode + "] " + command.redacted());
        GameLauncher.GameProcess game = launcher.launch(command, line -> {
            synchronized (writeLock) {
                try {
                    writer.write(line);
                    writer.newLine();
                    writer.flush();
                } catch (IOException ignored) {
                    // diagnostics are best-effort
                }
            }
            // The integrated server logs this when the player actually enters the world;
            // earlier lines such as "Time elapsed" only mean the server started.
            if (line.contains("joined the game")) {
                if (joined.compareAndSet(false, true)) joinedAt.set(System.currentTimeMillis());
            }
            if (line.contains("[AETHER]")) sawAether.set(true);
            if (line.contains("Mixin") || line.contains("mixin")) sawMixin.set(true);
            if (line.contains("Fabric Loader") || line.contains("fabricloader")) sawLoader.set(true);
            if (line.contains("Exception") || line.contains("FATAL")) sawCrash.set(true);
            System.out.println("[" + mode + "] " + line);
        }, code -> { });

        Path report = instance.gameDir().resolve("aether-bridge-verification.json");
        Path screenshot = instance.gameDir().resolve("screenshots").resolve("aether-bridge-proof.png");
        long deadline = System.currentTimeMillis() + 300_000;
        boolean reportSeen = false;
        while (System.currentTimeMillis() < deadline) {
            if (Files.isRegularFile(report)) {
                reportSeen = true;
                if (!game.isRunning()
                        || (joined.get() && System.currentTimeMillis() - joinedAt.get() > 25_000)) break;
            }
            if (!game.isRunning()) break;
            if (!bridgeVerification && joined.get()
                    && System.currentTimeMillis() - joinedAt.get() > 10_000) {
                break;
            }
            Thread.sleep(500);
        }
        boolean stillRunning = game.isRunning();
        if (stillRunning) {
            game.stop();
            for (int i = 0; i < 20 && game.isRunning(); i++) Thread.sleep(500);
        }
        writer.close();

        int nativesExtracted = 0;
        boolean liblwjgl = false;
        if (Files.isDirectory(plan.nativesDirectory)) {
            try (var stream = Files.walk(plan.nativesDirectory)) {
                for (Path file : stream.toList()) {
                    if (!Files.isRegularFile(file)) continue;
                    nativesExtracted++;
                    if (file.getFileName().toString().startsWith("liblwjgl")) liblwjgl = true;
                }
            }
        }

        Json result = Json.object()
                .put("mode", mode)
                .put("minecraft", MC)
                .put("loader", mode)
                .put("loaderVersion", mode.equals("fabric") ? FABRIC_LOADER : "")
                .put("java", java.display())
                .put("clientJar", Files.isRegularFile(plan.clientJar))
                .put("profile", plan.profileId)
                .put("assets", plan.assetIndex == null ? 0 : plan.assetIndex.objects().size())
                .put("libraries", plan.libraries.size())
                .put("nativeArchives", plan.natives.size())
                .put("nativesExtracted", nativesExtracted)
                .put("liblwjgl", liblwjgl)
                .put("classpathEntries", plan.classpath().size())
                .put("installSucceeded", true)
                .put("installFilesPlanned", installed.downloads())
                .put("installMegabytesPlanned", installed.bytes() / (1024 * 1024))
                .put("requestedWorld", WORLD)
                .put("joinedWorld", joined.get())
                .put("sawAetherLog", sawAether.get())
                .put("sawMixinLog", sawMixin.get())
                .put("sawFabricLoaderLog", sawLoader.get())
                .put("sawCrashMarker", sawCrash.get())
                .put("reportWritten", reportSeen)
                .put("screenshot", Files.isRegularFile(screenshot))
                .put("stoppedByHarness", stillRunning)
                .put("durationSeconds", (System.currentTimeMillis() - started) / 1000);
        if (reportSeen) {
            Json bridge = JsonFile.read(report);
            result.put("bridgeReport", bridge);
            Files.copy(report, evidence.resolve("fabric-bridge-verification.json"),
                    StandardCopyOption.REPLACE_EXISTING);
        }
        if (Files.isRegularFile(screenshot)) {
            Files.copy(screenshot, evidence.resolve("fabric-bridge-proof.png"),
                    StandardCopyOption.REPLACE_EXISTING);
        }
        return result;
    }

    private static String sha256(Path file) throws IOException {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(Files.readAllBytes(file));
            StringBuilder hex = new StringBuilder();
            for (byte value : digest) hex.append(String.format("%02x", value));
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void copyDirectory(Path source, Path target) throws IOException {
        try (var stream = Files.walk(source)) {
            for (Path path : stream.toList()) {
                Path destination = target.resolve(source.relativize(path).toString());
                if (Files.isDirectory(path)) Files.createDirectories(destination);
                else Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }
}
