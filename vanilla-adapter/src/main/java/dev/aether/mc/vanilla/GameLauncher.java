package dev.aether.mc.vanilla;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.aether.core.AetherPaths;
import dev.aether.core.Log;
import dev.aether.core.instance.Instance;
import dev.aether.core.json.Json;
import dev.aether.mc.version.JavaRuntime;

/**
 * Builds a Mojang-compliant launch command and starts the game.
 *
 * <p>Every placeholder is substituted explicitly; unknown placeholders are removed rather
 * than passed literally (which makes the game print confusing parser errors). The access
 * token is redacted from logs and console echoes.</p>
 */
public final class GameLauncher {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)}");

    public record Credentials(String username, String uuid, String accessToken, String userType, String xuid) {
        public static Credentials offline(String name) {
            String clean = name == null || name.isBlank() ? "Player" : name.replaceAll("[^A-Za-z0-9_]", "");
            if (clean.length() > 16) clean = clean.substring(0, 16);
            if (clean.length() < 3) clean = "Player";
            return new Credentials(clean, "00000000000000000000000000000000", "0", "legacy", "");
        }
    }

    public record Command(List<String> argv, Path directory, String profileId) {
        public String redacted() {
            List<String> copy = new ArrayList<>(argv);
            for (int i = 0; i < copy.size(); i++) {
                String value = copy.get(i);
                if (value.startsWith("--accessToken")) {
                    if (value.contains("=")) copy.set(i, "--accessToken=***");
                    else if (i + 1 < copy.size()) copy.set(i + 1, "***");
                }
            }
            return String.join(" ", copy);
        }
    }

    public static final class GameProcess {
        private final Process process;
        private final List<String> output = new CopyOnWriteArrayList<>();
        private final List<Consumer<String>> listeners = new CopyOnWriteArrayList<>();
        private final List<Consumer<Integer>> exitListeners = new CopyOnWriteArrayList<>();
        private volatile boolean running = true;

        GameProcess(Process process) {
            this.process = process;
            Thread pump = new Thread(this::pump, "aether-game-output");
            pump.setDaemon(true);
            pump.start();
            Thread waiter = new Thread(() -> {
                try {
                    int code = process.waitFor();
                    running = false;
                    for (Consumer<Integer> listener : exitListeners) {
                        try {
                            listener.accept(code);
                        } catch (RuntimeException ignored) {
                            // ignore
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, "aether-game-wait");
            waiter.setDaemon(true);
            waiter.start();
        }

        private void pump() {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(),
                    StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.add(line);
                    while (output.size() > 800) output.remove(0);
                    Log.info("[MC] " + line);
                    for (Consumer<String> listener : listeners) {
                        try {
                            listener.accept(line);
                        } catch (RuntimeException ignored) {
                            // ignore
                        }
                    }
                }
            } catch (IOException e) {
                Log.debug("Game output stream closed: " + e.getMessage());
            }
        }

        public boolean isRunning() {
            return running;
        }

        public long pid() {
            return process.pid();
        }

        public List<String> output() {
            return List.copyOf(output);
        }

        public void onOutput(Consumer<String> listener) {
            if (listener != null) listeners.add(listener);
        }

        public void onExit(Consumer<Integer> listener) {
            if (listener != null) exitListeners.add(listener);
        }

        public void stop() {
            if (!process.isAlive()) return;
            process.descendants().forEach(ProcessHandle::destroy);
            process.destroy();
            try {
                if (!process.waitFor(8, TimeUnit.SECONDS)) process.destroyForcibly();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                process.destroyForcibly();
            }
        }
    }

    public Command build(Instance instance, InstallPlan plan, Credentials credentials, JavaRuntime.Runtime java,
                         String extraJvmArgs, String extraGameArgs) {
        if (java == null) throw new InstallException("No Java runtime selected");
        if (java.major() < plan.requiredJavaMajor) {
            throw new InstallException("Minecraft " + instance.mcVersion + " needs Java "
                    + plan.requiredJavaMajor + " but " + java.display() + " was selected");
        }
        if (!Files.isRegularFile(plan.clientJar)) {
            throw new InstallException("The Minecraft client jar is missing — run Repair first");
        }
        Path gameDir = instance.gameDir();
        try {
            Files.createDirectories(gameDir);
            Files.createDirectories(plan.nativesDirectory);
        } catch (IOException e) {
            throw new InstallException("Cannot create the game directory: " + e.getMessage(), e);
        }

        String assetIndexId = plan.assetIndex == null ? plan.baseVersion.get("assets").asString("legacy")
                : plan.assetIndex.id();
        Map<String, String> vars = new java.util.LinkedHashMap<>();
        vars.put("auth_player_name", credentials.username());
        vars.put("version_name", plan.profileId);
        vars.put("game_directory", gameDir.toAbsolutePath().toString());
        vars.put("assets_root", plan.assetsDirectory.toAbsolutePath().toString());
        vars.put("assets_index_name", assetIndexId);
        vars.put("auth_uuid", credentials.uuid());
        vars.put("auth_access_token", credentials.accessToken());
        vars.put("clientid", credentials.xuid());
        vars.put("auth_xuid", credentials.xuid());
        vars.put("user_type", credentials.userType());
        vars.put("version_type", plan.resolved.get("type").asString("release"));
        vars.put("natives_directory", plan.nativesDirectory.toAbsolutePath().toString());
        vars.put("launcher_name", "AETHER");
        vars.put("launcher_version", "1.0.0");
        vars.put("classpath", joinClasspath(plan.classpath()));
        vars.put("classpath_separator", File.pathSeparator);
        vars.put("library_directory", AetherPaths.libraries().toAbsolutePath().toString());
        vars.put("auth_session", "token:" + credentials.accessToken() + ":" + credentials.uuid());
        vars.put("user_properties", "{}");
        vars.put("resolution_width", "1280");
        vars.put("resolution_height", "720");
        vars.put("quickPlayPath", "");
        vars.put("quickPlaySingleplayer", "");
        vars.put("quickPlayMultiplayer", instance.serverAddress == null ? "" : instance.serverAddress);
        vars.put("quickPlayRealms", "");

        List<String> argv = new ArrayList<>();
        argv.add(java.path());

        int memory = Math.max(512, instance.memoryMb);
        argv.add("-Xmx" + memory + "M");
        argv.add("-Xms" + Math.min(memory, Math.max(512, memory / 2)) + "M");
        argv.add("-Djava.library.path=" + plan.nativesDirectory.toAbsolutePath());
        argv.add("-Dminecraft.launcher.brand=AETHER");
        argv.add("-Dminecraft.launcher.version=1.0.0");
        argv.add("-Dfile.encoding=UTF-8");
        if (plan.loggingConfig != null && Files.isRegularFile(plan.loggingConfig)) {
            argv.add("-Dlog4j.configurationFile=" + plan.loggingConfig.toAbsolutePath());
        }

        RuleEvaluator.Features features = new RuleEvaluator.Features(false, true, false, false, Map.of());
        Json jvmArguments = plan.resolved.get("arguments").get("jvm");
        if (jvmArguments.isArray()) {
            addArguments(argv, jvmArguments, vars, features);
        }
        if (extraJvmArgs != null && !extraJvmArgs.isBlank()) {
            argv.addAll(splitArguments(extraJvmArgs));
        }
        argv.add("-cp");
        argv.add(joinClasspath(plan.classpath()));
        argv.add(plan.mainClass);

        Json gameArguments = plan.resolved.get("arguments").get("game");
        String legacy = plan.resolved.get("minecraftArguments").asString("");
        if (gameArguments.isArray() && gameArguments.size() > 0) {
            addArguments(argv, gameArguments, vars, features);
        } else if (!legacy.isBlank()) {
            for (String token : splitArguments(legacy)) {
                argv.add(substitute(token, vars));
            }
        } else {
            throw new InstallException("The version profile has no game arguments");
        }

        if (extraGameArgs != null && !extraGameArgs.isBlank()) {
            argv.addAll(splitArguments(extraGameArgs));
        }
        if (instance.serverAddress != null && !instance.serverAddress.isBlank()) {
            String address = instance.serverAddress.trim();
            String host = address;
            String port = "";
            int colon = address.lastIndexOf(':');
            if (colon > 0 && address.indexOf(':') == colon) {
                host = address.substring(0, colon);
                port = address.substring(colon + 1);
            }
            argv.add("--server");
            argv.add(host);
            if (!port.isBlank()) {
                argv.add("--port");
                argv.add(port);
            }
        }
        return new Command(List.copyOf(argv), gameDir, plan.profileId);
    }

    private void addArguments(List<String> argv, Json arguments, Map<String, String> vars,
                              RuleEvaluator.Features features) {
        for (Json entry : arguments.values()) {
            if (entry.isString()) {
                String value = substitute(entry.asString(""), vars);
                if (!value.isBlank()) argv.add(value);
            } else if (entry.isObject()) {
                if (!RuleEvaluator.allowed(entry.get("rules"), features)) continue;
                Json value = entry.get("value");
                if (value.isString()) {
                    String substituted = substitute(value.asString(""), vars);
                    if (!substituted.isBlank()) argv.add(substituted);
                } else if (value.isArray()) {
                    for (Json part : value.values()) {
                        String substituted = substitute(part.asString(""), vars);
                        if (!substituted.isBlank()) argv.add(substituted);
                    }
                }
            }
        }
    }

    private String substitute(String template, Map<String, String> vars) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String value = vars.getOrDefault(matcher.group(1), "");
            matcher.appendReplacement(sb, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    /** Splits a command line respecting single and double quotes. */
    public static List<String> splitArguments(String line) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean single = false;
        boolean doubleQuote = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\'' && !doubleQuote) {
                single = !single;
            } else if (c == '"' && !single) {
                doubleQuote = !doubleQuote;
            } else if (Character.isWhitespace(c) && !single && !doubleQuote) {
                if (!current.isEmpty()) {
                    result.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (!current.isEmpty()) result.add(current.toString());
        return result;
    }

    private String joinClasspath(List<Path> paths) {
        StringBuilder sb = new StringBuilder();
        for (Path path : paths) {
            if (sb.length() > 0) sb.append(File.pathSeparatorChar);
            sb.append(path.toAbsolutePath());
        }
        return sb.toString();
    }

    public GameProcess launch(Command command, Consumer<String> output, Consumer<Integer> exit) {
        try {
            ProcessBuilder builder = new ProcessBuilder(command.argv());
            builder.directory(command.directory().toFile());
            builder.redirectErrorStream(true);
            builder.environment().put("JAVA_TOOL_OPTIONS", "");
            Process process = builder.start();
            GameProcess game = new GameProcess(process);
            if (output != null) game.onOutput(output);
            if (exit != null) game.onExit(exit);
            Log.info("Launched " + command.profileId() + " (pid " + process.pid() + ")");
            Log.debug("Command: " + command.redacted());
            return game;
        } catch (IOException e) {
            throw new InstallException("Could not start Minecraft: " + e.getMessage(), e);
        }
    }

    public static String requiredJavaMessage(String mcVersion, int required) {
        return String.format(Locale.ROOT, "Minecraft %s requires Java %d or newer.", mcVersion, required);
    }
}
