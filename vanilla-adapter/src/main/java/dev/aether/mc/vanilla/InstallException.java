package dev.aether.mc.vanilla;

/** Installation or launch failure with a message safe to show in the UI. */
public class InstallException extends RuntimeException {

    public InstallException(String message) {
        super(message);
    }

    public InstallException(String message, Throwable cause) {
        super(message, cause);
    }
}
