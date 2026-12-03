package dev.aether.mc.vanilla;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import dev.aether.core.json.Json;

/** Everything required to install and launch one instance. */
public final class InstallPlan {

    public record LibraryFile(Path path, DownloadInfo info, boolean takesClasspath) {
    }

    public record NativeFile(Path archive, Path targetDirectory, List<String> excludes) {
    }

    public record AssetFile(AssetIndex.Asset asset, Path target) {
    }

    public String profileId;
    public String clientVersionId;
    public Json resolved;
    public Json baseVersion;
    public Path clientJar;
    public DownloadInfo clientDownload;
    public Path nativesDirectory;
    public Path assetsDirectory;
    public Path assetIndexFile;
    public DownloadInfo assetIndexDownload;
    public AssetIndex assetIndex;
    public Path loggingConfig;
    public DownloadInfo loggingDownload;
    public final List<LibraryFile> libraries = new ArrayList<>();
    public final List<NativeFile> natives = new ArrayList<>();
    public final List<AssetFile> assets = new ArrayList<>();
    public String mainClass;
    public int requiredJavaMajor = 8;
    public long estimatedBytes;

    public List<Path> classpath() {
        List<Path> paths = new ArrayList<>();
        paths.add(clientJar);
        for (LibraryFile library : libraries) {
            if (library.takesClasspath()) paths.add(library.path());
        }
        return paths;
    }
}
