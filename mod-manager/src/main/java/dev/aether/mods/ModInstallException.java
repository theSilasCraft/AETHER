package dev.aether.mods;

/** Installation error with an optional official page the user can open instead. */
public final class ModInstallException extends RuntimeException {

    private final String pageUrl;

    public ModInstallException(String message) {
        this(message, "");
    }

    public ModInstallException(String message, String pageUrl) {
        super(message);
        this.pageUrl = pageUrl == null ? "" : pageUrl;
    }

    public String pageUrl() {
        return pageUrl;
    }

    public boolean hasPage() {
        return !pageUrl.isBlank();
    }
}
