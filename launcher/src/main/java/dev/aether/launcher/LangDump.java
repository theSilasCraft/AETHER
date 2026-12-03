package dev.aether.launcher;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import dev.aether.core.module.Module;
import dev.aether.core.module.ModuleRegistry;
import dev.aether.core.setting.Setting;
import dev.aether.modules.Modules;

/**
 * Maintenance utility that lists every module, setting and option identifier so the
 * language catalogue can be checked for completeness. Invoked with {@code --dump-lang}.
 */
final class LangDump {

    private LangDump() {
    }

    static void run() throws Exception {
        ModuleRegistry registry = Modules.createRegistry();
        StringBuilder out = new StringBuilder();
        for (Module module : registry.all()) {
            out.append("module\t").append(module.id()).append("\tname\t").append(prettify(module.id()))
                    .append('\n');
            out.append("module\t").append(module.id()).append("\tdescription\t").append(prettify(module.id()))
                    .append('\n');
            for (Setting<?> setting : module.settings()) {
                String base = module.id() + "\t" + setting.id();
                out.append("setting\t").append(base).append("\tname\t").append(prettify(setting.id())).append('\n');
                out.append("setting\t").append(base).append("\tdescription\t").append(prettify(setting.id()))
                        .append('\n');
                for (String option : setting.options()) {
                    out.append("option\t").append(base).append('\t').append(option).append('\t')
                            .append(prettify(option)).append('\n');
                }
            }
        }
        Path target = Path.of("/tmp/aether-module-keys.tsv");
        Files.writeString(target, out.toString(), StandardCharsets.UTF_8);
        System.out.println("Wrote " + registry.all().size() + " modules to " + target);
    }

    private static String prettify(String id) {
        String spaced = id.toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }
}
