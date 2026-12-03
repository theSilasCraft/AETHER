package dev.aether.launcher;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import dev.aether.core.Log;

/** Desktop entry point for AETHER CLIENT. */
public final class AetherLauncher {

    private AetherLauncher() {
    }

    public static void main(String[] args) throws Exception {
        for (String arg : args) {
            if (arg.equals("--dump-lang")) {
                LangDump.run();
                return;
            }
        }
        System.setProperty("apple.awt.application.name", "AETHER Client");
        System.setProperty("apple.laf.useScreenMenuBar", "true");
        System.setProperty("sun.java2d.uiScale.enabled", "true");
        if (java.awt.GraphicsEnvironment.isHeadless()) {
            System.err.println("AETHER Launcher requires a graphical desktop session.");
            System.exit(2);
        }
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            Log.error("Unhandled exception on " + thread.getName(), error);
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null,
                    error.getMessage() == null ? error.toString() : error.getMessage(),
                    "AETHER Client", JOptionPane.ERROR_MESSAGE));
        });
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
            // The custom-painted UI does not depend on the look and feel.
        }
        SwingUtilities.invokeLater(() -> {
            try {
                new AetherApp().start();
            } catch (Throwable error) {
                Log.error("AETHER failed to start", error);
                JOptionPane.showMessageDialog(null,
                        "AETHER could not start:\n" + (error.getMessage() == null ? error.toString()
                                : error.getMessage()), "AETHER Client", JOptionPane.ERROR_MESSAGE);
                System.exit(1);
            }
        });
    }
}
