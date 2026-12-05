package dev.aether.launcher;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import dev.aether.auth.AccountStore;
import dev.aether.core.Log;
import dev.aether.glass.GlassQuality;
import dev.aether.i18n.Localizer;
import dev.aether.launcher.screens.AccountScreen;
import dev.aether.launcher.screens.ClientScreen;
import dev.aether.launcher.screens.CosmeticsScreen;
import dev.aether.launcher.screens.DownloadsScreen;
import dev.aether.launcher.screens.FriendsScreen;
import dev.aether.launcher.screens.HomeScreen;
import dev.aether.launcher.screens.HudEditorScreen;
import dev.aether.launcher.screens.ModpacksScreen;
import dev.aether.launcher.screens.ModsScreen;
import dev.aether.launcher.screens.PlayScreen;
import dev.aether.launcher.screens.ProfilesScreen;
import dev.aether.launcher.screens.SettingsScreen;
import dev.aether.launcher.screens.VersionsScreen;
import dev.aether.render.Background;
import dev.aether.render.Colors;
import dev.aether.render.Fonts;
import dev.aether.render.Icons;
import dev.aether.render.Rect;
import dev.aether.render.Shapes;
import dev.aether.render.Text;
import dev.aether.ui.IconButton;
import dev.aether.ui.Modal;
import dev.aether.ui.Modals;
import dev.aether.ui.PopupHost;
import dev.aether.ui.Screen;
import dev.aether.ui.TextButton;
import dev.aether.ui.TextInput;
import dev.aether.ui.ToastCenter;
import dev.aether.ui.UiContext;
import dev.aether.ui.Widget;

/** The frameless AETHER launcher window. All chrome is drawn with the Liquid Glass system. */
public final class AppWindow extends JFrame implements PopupHost {

    private final AetherApp app;
    private final UiContext uiCtx;
    private final RootPanel root;
    private final Map<String, Screen> screens = new LinkedHashMap<>();
    private final List<NavItem> nav = new ArrayList<>();
    private final TextInput search;
    private final IconButton minimize = new IconButton("minus", this::minimise);
    private final IconButton maximise = new IconButton("stop", this::toggleMaximise);
    private final IconButton close = new IconButton("close", this::requestClose);
    private String currentId = "home";
    private float scale = 1f;
    private int baseWidth = 1280;
    private int baseHeight = 840;
    private Rect sidebar = Rect.EMPTY;
    private Rect header = Rect.EMPTY;
    private Rect content = Rect.EMPTY;
    private Rect searchBounds = Rect.EMPTY;
    private Rect languageBounds = Rect.EMPTY;
    private Rect accountBounds = Rect.EMPTY;
    private Rect accountCardBounds = Rect.EMPTY;
    private Rect brandBounds = Rect.EMPTY;
    private Widget popup;
    private Modal modal;
    private boolean dragging;
    private Point dragStart;
    private Point windowStart;
    private long lastNanos = System.nanoTime();
    private long lastBackdrop;
    private float sceneTime;
    private boolean langHover;
    private boolean accountHover;
    private boolean accountCardHover;
    private float busyPhase;

    /** Backdrop rendering runs here, never on the EDT: one frame costs tens of milliseconds. */
    private final java.util.concurrent.ExecutorService backdropWorker =
            java.util.concurrent.Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "aether-backdrop");
                thread.setDaemon(true);
                return thread;
            });
    private final Object backdropLock = new Object();
    private boolean backdropInFlight;
    private boolean shuttingDown;
    private BackdropKey lastBackdropKey;
    private BackdropKey lastGlassKey;
    private int glassVersion = -1;
    private int glassWidth = -1;
    private int glassHeight = -1;
    private volatile long backdropRetryAt;

    private static final long FAILED_BACKDROP_RETRY_MS = 1000;

    private static final int SIDEBAR_WIDTH = 238;
    private static final int HEADER_HEIGHT = 78;
    private static final int PAD = 20;
    private static final Color WINDOW_BG = new Color(4, 6, 11);

    /** Everything that invalidates a static backdrop. */
    private record BackdropKey(int width, int height, Background.Palette palette, int level,
                               boolean motion) {
    }

    public AppWindow(AetherApp app) {
        super("AETHER Client");
        this.app = app;
        this.uiCtx = app.ui;
        setUndecorated(true);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1080, 700));
        // Keep the native window opaque. A per-pixel translucent Swing window is composited
        // by the window server on every repaint and visibly flickers at animation rates on
        // macOS. The rounded shape already clips the corners, so nothing is lost visually.
        setBackground(WINDOW_BG);
        root = new RootPanel();
        setContentPane(root);
        setSize(Math.max(1080, app.config.windowWidth), Math.max(700, app.config.windowHeight));
        setLocationRelativeTo(null);
        if (app.config.startMaximised) setExtendedState(JFrame.MAXIMIZED_BOTH);

        search = new TextInput("", "common.search", value -> {
            Screen screen = screen();
            if (screen != null) screen.onSearch(value);
        }).icon("search").maxLength(80);
        search.bounds = Rect.EMPTY;

        registerScreens();
        registerEvents();
        layoutWindow();
        applyScale();
        startTimer();
        setVisible(false);
    }

    private void registerScreens() {
        addScreen(new HomeScreen(app));
        addScreen(new PlayScreen(app));
        addScreen(new VersionsScreen(app));
        addScreen(new ModsScreen(app));
        addScreen(new ModpacksScreen(app));
        addScreen(new ClientScreen(app));
        addScreen(new HudEditorScreen(app));
        addScreen(new FriendsScreen(app));
        addScreen(new CosmeticsScreen(app));
        addScreen(new ProfilesScreen(app));
        addScreen(new DownloadsScreen(app));
        addScreen(new SettingsScreen(app));
        addScreen(new AccountScreen(app));
        nav.add(new NavItem("home", "home", "home"));
        nav.add(new NavItem("play", "play", "play"));
        nav.add(new NavItem("versions", "versions", "layers"));
        nav.add(new NavItem("mods", "mods", "box"));
        nav.add(new NavItem("modpacks", "modpacks", "grid"));
        nav.add(new NavItem("client", "client", "sliders"));
        nav.add(new NavItem("hud_editor", "hud_editor", "monitor"));
        nav.add(new NavItem("friends", "friends", "users"));
        nav.add(new NavItem("cosmetics", "cosmetics", "sparkles"));
        nav.add(new NavItem("profiles", "profiles", "user"));
        nav.add(new NavItem("downloads", "downloads", "download"));
        nav.add(new NavItem("settings", "settings", "settings"));
        nav.add(new NavItem("account", "account", "account"));
    }

    private void addScreen(Screen screen) {
        screens.put(screen.id(), screen);
        if (screen instanceof dev.aether.launcher.screens.LauncherScreen launcherScreen) {
            launcherScreen.setShell(this);
        }
    }

    public Screen screen() {
        return screens.get(currentId);
    }

    public String currentScreenId() {
        return currentId;
    }

    public UiContext ui() {
        return uiCtx;
    }

    public AetherApp app() {
        return app;
    }

    /* --------------------------------------------------------------------- layout */

    private void registerEvents() {
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                requestClose();
            }
        });
        root.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                Point base = toBase(event.getPoint());
                int button = event.getButton();
                if (popup != null) {
                    if (popup.mousePressed(base.x, base.y, button)) return;
                    if (!popup.bounds.contains(base.x, base.y)) closePopup();
                }
                if (modal != null) {
                    modal.mousePressed(base.x, base.y, button);
                    return;
                }
                if (app.toasts.mousePressed(base.x, base.y)) return;
                if (headerControls(base)) return;
                if (pressNav(base)) return;
                if (search.visible && search.bounds.contains(base.x, base.y)) {
                    search.mousePressed(base.x, base.y, button);
                    search.focus();
                    root.requestFocusInWindow();
                    return;
                }
                search.onFocusLost();
                if (base.y < header.h() && event.getClickCount() == 2) {
                    toggleMaximise();
                    return;
                }
                if (base.y < header.h()) {
                    dragging = true;
                    dragStart = event.getPoint();
                    windowStart = getLocation();
                    return;
                }
                Screen screen = screen();
                if (screen != null) screen.mousePressed(base.x, base.y, button);
                root.requestFocusInWindow();
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                Point base = toBase(event.getPoint());
                if (popup != null) {
                    popup.mouseReleased(base.x, base.y, event.getButton());
                    return;
                }
                if (modal != null) {
                    modal.mouseReleased(base.x, base.y, event.getButton());
                    return;
                }
                dragging = false;
                Screen screen = screen();
                if (screen != null) screen.mouseReleased(base.x, base.y, event.getButton());
            }

            @Override
            public void mouseClicked(MouseEvent event) {
                Point base = toBase(event.getPoint());
                if (modal != null || popup != null) return;
                if (languageBounds.contains(base.x, base.y)) {
                    app.setLanguage(app.loc.language() == Localizer.Language.EN_US
                            ? Localizer.Language.DE_DE : Localizer.Language.EN_US);
                } else if (accountBounds.contains(base.x, base.y)
                        || accountCardBounds.contains(base.x, base.y)) {
                    navigate("account");
                }
            }
        });
        root.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent event) {
                Point base = toBase(event.getPoint());
                if (dragging) return;
                if (popup != null && popup.mouseMoved(base.x, base.y)) return;
                if (modal != null) {
                    modal.mouseMoved(base.x, base.y);
                    return;
                }
                langHover = languageBounds.contains(base.x, base.y);
                accountHover = accountBounds.contains(base.x, base.y);
                accountCardHover = accountCardBounds.contains(base.x, base.y);
                Screen screen = screen();
                if (screen != null) screen.mouseMoved(base.x, base.y);
                Cursor cursor = (langHover || accountHover || accountCardHover || hoverNav(base))
                        ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor();
                root.setCursor(cursor);
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                Point base = toBase(event.getPoint());
                if (dragging) {
                    Point now = event.getLocationOnScreen();
                    setLocation(windowStart.x + now.x - dragStart.x, windowStart.y + now.y - dragStart.y);
                    return;
                }
                if (popup != null) {
                    popup.mouseDragged(base.x, base.y, event.getButton());
                } else if (modal != null) {
                    modal.mouseDragged(base.x, base.y, event.getButton());
                } else {
                    Screen screen = screen();
                    if (screen != null) screen.mouseDragged(base.x, base.y, event.getButton());
                }
            }
        });
        root.addMouseWheelListener((MouseWheelEvent event) -> {
            Point base = toBase(event.getPoint());
            float delta = (float) event.getPreciseWheelRotation();
            if (popup != null && popup.mouseWheel(base.x, base.y, delta)) {
                // popup consumed the wheel
            } else if (modal != null) {
                modal.mouseWheel(base.x, base.y, delta);
            } else {
                Screen screen = screen();
                if (screen != null) screen.mouseWheel(base.x, base.y, delta);
            }
        });
        root.setFocusable(true);
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
                KeyStroke.getKeyStroke(KeyEvent.VK_F, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()),
                "focus-search");
        root.getActionMap().put("focus-search", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (search.visible) {
                    search.focus();
                    root.requestFocusInWindow();
                }
            }
        });
        root.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    if (modal != null) {
                        modal.requestClose();
                        return;
                    }
                    if (popup != null) {
                        closePopup();
                        return;
                    }
                }
                if (search.visible && search.isFocused()
                        && search.keyPressed(event.getKeyCode(), KeyEvent.CHAR_UNDEFINED)) return;
                if (modal != null) {
                    if (modal.keyPressed(event.getKeyCode(), KeyEvent.CHAR_UNDEFINED)) return;
                } else if (popup != null) {
                    if (popup.keyPressed(event.getKeyCode(), KeyEvent.CHAR_UNDEFINED)) return;
                }
                Screen screen = screen();
                if (screen != null && screen.keyPressed(event.getKeyCode(), KeyEvent.CHAR_UNDEFINED)) return;
                if (event.getKeyCode() == KeyEvent.VK_V
                        && (event.getModifiersEx() & Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()) != 0) {
                    Widget focused = modal != null ? modal.focusedChild() : screen == null ? null
                            : screen.focusedWidget();
                    if (focused instanceof TextInput input) {
                        try {
                            Object value = Toolkit.getDefaultToolkit().getSystemClipboard()
                                    .getData(java.awt.datatransfer.DataFlavor.stringFlavor);
                            if (value instanceof String text) input.paste(text);
                        } catch (Exception ignored) {
                            // clipboard can be unavailable
                        }
                    }
                }
            }

            @Override
            public void keyTyped(KeyEvent event) {
                char character = event.getKeyChar();
                if (character == KeyEvent.CHAR_UNDEFINED || Character.isISOControl(character)) return;
                if (search.visible && search.isFocused()) {
                    search.keyPressed(0, character);
                    return;
                }
                if (modal != null) {
                    if (modal.keyPressed(0, character)) return;
                } else if (popup != null) {
                    if (popup.keyPressed(0, character)) return;
                }
                Screen screen = screen();
                if (screen != null) screen.keyPressed(0, character);
            }
        });
    }

    private boolean headerControls(Point base) {
        for (IconButton button : List.of(minimize, maximise, close)) {
            if (button.bounds.contains(base.x, base.y)) {
                button.mousePressed(base.x, base.y, 1);
                button.mouseReleased(base.x, base.y, 1);
                return true;
            }
        }
        return false;
    }

    private boolean hoverNav(Point base) {
        for (NavItem item : nav) if (item.bounds.contains(base.x, base.y)) return true;
        return false;
    }

    private boolean pressNav(Point base) {
        for (NavItem item : nav) {
            if (item.bounds.contains(base.x, base.y)) {
                navigate(item.id);
                return true;
            }
        }
        return false;
    }

    private Point toBase(Point point) {
        return new Point(Math.round(point.x / scale), Math.round(point.y / scale));
    }

    private void layoutWindow() {
        scale = Math.max(0.8f, Math.min(1.3f, app.config.uiScale));
        baseWidth = Math.max(1000, Math.round(root.getWidth() / scale));
        baseHeight = Math.max(640, Math.round(root.getHeight() / scale));
        sidebar = new Rect(0, 0, SIDEBAR_WIDTH, baseHeight);
        header = new Rect(SIDEBAR_WIDTH, 0, baseWidth - SIDEBAR_WIDTH, HEADER_HEIGHT);
        content = new Rect(SIDEBAR_WIDTH + PAD, HEADER_HEIGHT + 8,
                baseWidth - SIDEBAR_WIDTH - PAD * 2, baseHeight - HEADER_HEIGHT - 20);
        float available = Math.max(260, baseHeight - 84 - 104);
        float step = Math.min(38, available / Math.max(1, nav.size()));
        float navY = 82;
        for (NavItem item : nav) {
            item.bounds = new Rect(14, navY, SIDEBAR_WIDTH - 28, Math.max(28, step - 2));
            navY += step;
        }
        float controlsY = 20;
        close.bounds = new Rect(baseWidth - 40, controlsY, 24, 24);
        maximise.bounds = new Rect(baseWidth - 70, controlsY, 24, 24);
        minimize.bounds = new Rect(baseWidth - 100, controlsY, 24, 24);
        float searchWidth = 244;
        searchBounds = new Rect(header.right() - searchWidth - 272, 24, searchWidth, 32);
        search.bounds = searchBounds;
        accountBounds = new Rect(header.right() - 262, 24, 102, 32);
        languageBounds = new Rect(header.right() - 152, 26, 44, 28);
        accountCardBounds = new Rect(12, baseHeight - 92, sidebar.w() - 24, 52);
        brandBounds = new Rect(18, 16, SIDEBAR_WIDTH - 36, 54);
        boolean supportsSearch = screen() != null && screen().searchPlaceholderKey() != null;
        search.visible = supportsSearch;
        Screen screen = screen();
        if (screen != null) screen.setArea(content);
        if (modal != null) modal.prepare(uiCtx, viewport());
    }

    private void applyScale() {
        try {
            setShape(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 18, 18));
        } catch (UnsupportedOperationException | java.awt.IllegalComponentStateException ignored) {
            // Some platforms cannot shape windows; the painted frame remains rounded.
        }
    }

    private void startTimer() {
        Timer timer = new Timer(1000 / Math.max(30, app.config.uiFpsCap), event -> {
            long now = System.nanoTime();
            float dt = Math.min(0.05f, (now - lastNanos) / 1_000_000_000f);
            lastNanos = now;
            if (!isShowing() || (getExtendedState() & JFrame.ICONIFIED) != 0) {
                // A hidden launcher must not animate, render or repaint: doing that while the
                // game runs is what kept a core busy in the background.
                lastBackdrop = 0;
                return;
            }
            busyPhase += dt;
            sceneTime += dt;
            app.preview.tick(dt);
            app.toasts.tick();
            if (screen() != null) screen().tick(dt);
            if (popup != null) popup.tick(dt);
            if (modal != null) modal.tick(dt);
            Point mouse = root.getMousePosition();
            Point base = mouse == null ? null : toBase(mouse);
            for (NavItem item : nav) item.update(dt, base);
            minimize.tick(dt);
            maximise.tick(dt);
            close.tick(dt);
            search.tick(dt);
            updateBackdrop();
            root.repaint();
        });
        timer.start();
    }

    /**
     * Requests the next backdrop frame from the backdrop worker. The EDT only publishes the
     * finished image, so a slow frame can never freeze input, painting or the animation loop.
     */
    private void updateBackdrop() {
        if (shuttingDown) return;
        long now = System.currentTimeMillis();
        if (now < backdropRetryAt) return;
        int fps = Math.max(0, app.config.backgroundFps);
        GlassQuality quality = app.config.glassQuality;
        int level = quality == GlassQuality.PERFORMANCE ? 0 : quality == GlassQuality.ULTRA ? 2 : 1;
        boolean motion = app.config.animations && !app.config.reducedMotion;
        BackdropKey key = new BackdropKey(baseWidth, baseHeight, uiCtx.theme.palette(), level, motion);
        if (fps == 0 && app.background.image() != null && key.equals(lastBackdropKey)) return;
        if (fps > 0 && now - lastBackdrop < 1000 / fps) return;
        synchronized (backdropLock) {
            if (backdropInFlight) return;
            backdropInFlight = true;
        }
        lastBackdrop = now;
        final int width = baseWidth;
        final int height = baseHeight;
        final float time = sceneTime;
        final var palette = uiCtx.theme.palette();
        backdropWorker.submit(() -> {
            BufferedImage rendered;
            try {
                rendered = app.background.render(width, height, time, palette, level, motion);
            } catch (Throwable error) {
                Log.warn("Backdrop render failed: " + error.getMessage());
                backdropRetryAt = System.currentTimeMillis() + FAILED_BACKDROP_RETRY_MS;
                synchronized (backdropLock) {
                    backdropInFlight = false;
                }
                return;
            }
            int version = app.background.version();
            SwingUtilities.invokeLater(() -> {
                synchronized (backdropLock) {
                    backdropInFlight = false;
                }
                if (shuttingDown) return;
                lastBackdropKey = key;
                if (width != glassWidth || height != glassHeight) {
                    glassWidth = width;
                    glassHeight = height;
                    glassVersion = -1;
                    lastGlassKey = null;
                }
                // The glass is frosted, so a slowly moving aurora does not need a new blur
                // every frame. Re-blur only when the palette, geometry, motion setting or
                // glass style actually changes; this keeps the expensive blur off most paints.
                if (glassVersion < 0 || !key.equals(lastGlassKey)) {
                    glassVersion = version;
                    lastGlassKey = key;
                }
                app.glass.setBackdrop(rendered, glassVersion, width, height);
                root.repaint();
            });
        });
    }

    /* ------------------------------------------------------------------- rendering */

    @Override
    public void setVisible(boolean visible) {
        super.setVisible(visible);
        if (visible) {
            layoutWindow();
            applyScale();
            lastBackdrop = 0;
            root.requestFocusInWindow();
        }
    }

    public void afterShow() {
        navigate(app.config.lastSection);
        if (app.config.firstRun) {
            showModal(new WelcomeModal());
        }
    }

    public void navigate(String id) {
        if (!screens.containsKey(id)) id = "home";
        if (screen() != null) screen().onHide();
        currentId = id;
        closePopup();
        app.glass.clearPanels();
        app.config.lastSection = id;
        app.configStore.saveSoon();
        search.setValue("");
        Screen screen = screen();
        if (screen != null) {
            screen.setArea(content);
            screen.onShow();
        }
        layoutWindow();
        root.repaint();
    }

    public void localeChanged() {
        for (Screen screen : screens.values()) screen.localeChanged();
        if (modal != null) modal.prepare(uiCtx, viewport());
        layoutWindow();
        root.repaint();
    }

    public void appearanceChanged() {
        layoutWindow();
        app.glass.invalidate();
        glassVersion = -1;
        lastGlassKey = null;
        lastBackdrop = 0;
        lastBackdropKey = null;
        root.repaint();
    }

    public void showError(String title, String message) {
        Modal error = new Modal("common.error") {
            private final TextButton ok = new TextButton("common.close", TextButton.Variant.PRIMARY,
                    this::requestClose);

            {
                add(ok);
            }

            @Override
            protected float preferredWidth() {
                return 520;
            }

            @Override
            protected float preferredHeight() {
                return 260;
            }

            @Override
            protected void layoutContent(Rect content) {
                ok.bounds = new Rect(content.right() - 100, content.bottom() - 34, 100, 34);
            }

            @Override
            protected void paintContent(Graphics2D g, UiContext ctx, Rect content) {
                float y = content.y() + 4;
                for (String line : Modals.wrap(ctx, message == null ? "" : message, content.w(), 11.5f)) {
                    ctx.text(g, line, content.x(), y, 11.5f, ctx.theme.textSecondary);
                    y += 18;
                }
            }
        };
        showModal(error);
    }

    private void requestClose() {
        if (app.config.confirmOnExit) {
            showModal(Modals.confirm(uiCtx, "exit.title", "exit.message", "exit.confirm", false, this::closeApp));
        } else {
            closeApp();
        }
    }

    private void closeApp() {
        shuttingDown = true;
        backdropWorker.shutdownNow();
        app.config.windowWidth = getWidth();
        app.config.windowHeight = getHeight();
        app.shutdown();
        dispose();
        System.exit(0);
    }

    private void minimise() {
        setState(JFrame.ICONIFIED);
    }

    private void toggleMaximise() {
        if ((getExtendedState() & JFrame.MAXIMIZED_BOTH) != 0) {
            setExtendedState(JFrame.NORMAL);
        } else {
            setExtendedState(JFrame.MAXIMIZED_BOTH);
        }
        SwingUtilities.invokeLater(() -> {
            layoutWindow();
            applyScale();
        });
    }

    /* ----------------------------------------------------------------- PopupHost */

    @Override
    public void showPopup(Widget popup) {
        this.popup = popup;
    }

    @Override
    public void closePopup() {
        popup = null;
    }

    @Override
    public Widget popup() {
        return popup;
    }

    @Override
    public Rect viewport() {
        return new Rect(0, 0, baseWidth, baseHeight);
    }

    @Override
    public void showModal(Modal modal) {
        this.modal = modal;
        modal.bind(this);
        modal.onClose(this::closeModal);
        modal.prepare(uiCtx, viewport());
        root.requestFocusInWindow();
    }

    @Override
    public void closeModal() {
        modal = null;
    }

    @Override
    public Modal modal() {
        return modal;
    }

    /* ---------------------------------------------------------------- root panel */

    private final class RootPanel extends JPanel {

        RootPanel() {
            setOpaque(true);
            setBackground(WINDOW_BG);
            setDoubleBuffered(true);
            addComponentListener(new java.awt.event.ComponentAdapter() {
                @Override
                public void componentResized(java.awt.event.ComponentEvent event) {
                    layoutWindow();
                    applyScale();
                    lastBackdrop = 0;
                    root.repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.scale(scale, scale);
            BufferedImage backdrop = app.background.image();
            if (backdrop != null) {
                g.drawImage(backdrop, 0, 0, baseWidth, baseHeight, null);
            } else {
                g.setColor(Colors.awt(uiCtx.theme.bgTop));
                g.fillRect(0, 0, baseWidth, baseHeight);
            }
            paintSidebar(g);
            paintHeader(g);
            Screen screen = screen();
            if (screen != null) screen.paint(g);
            paintBrand(g);
            paintBusy(g);
            if (popup != null) popup.paint(g, uiCtx);
            if (modal != null) modal.paint(g, uiCtx);
            app.toasts.paint(g, uiCtx, new Rect(baseWidth - 380, 70, 360, baseHeight - 90));
            g.dispose();
        }

        private void paintSidebar(Graphics2D g) {
            uiCtx.panel(g, new Rect(-12, -12, sidebar.w() + 12, sidebar.h() + 24), 0, 1);
            g.setColor(Colors.awt(Colors.withAlpha(0xFFFFFFFF, 18)));
            g.drawLine((int) sidebar.w() - 1, 0, (int) sidebar.w() - 1, baseHeight);
            for (NavItem item : nav) {
                item.paint(g, uiCtx);
            }
            // Account card at the bottom; the whole card opens the account screen.
            Rect card = accountCardBounds;
            uiCtx.inset(g, card, 12, 0.6f);
            if (accountCardHover) {
                Shapes.fillRound(g, card.x(), card.y(), card.w(), card.h(), 12,
                        Colors.withAlpha(uiCtx.theme.accent, 20));
            }
            AccountStore.Account account = app.accounts.selected();
            String name = account == null ? uiCtx.tr("sidebar.not_signed_in") : account.name;
            Shapes.fillRound(g, card.x() + 9, card.y() + 12, 28, 28, 14, Colors.withAlpha(uiCtx.theme.accent, 60));
            Text.drawCentered(g, name.isBlank() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT),
                    card.x() + 23, card.y() + 18, Fonts.semibold(11), Colors.opaque(uiCtx.theme.accent));
            String badge = app.cosmetics.equipped(dev.aether.cosmetics.Cosmetics.Type.BADGE);
            if (account != null && badge != null && !badge.isBlank() && !badge.equals("badge_none")) {
                int badgeColour = switch (badge) {
                    case "badge_founder" -> 0xFFFBBF24;
                    case "badge_beta" -> 0xFF22D3EE;
                    default -> uiCtx.theme.accent;
                };
                Shapes.fill(g, Shapes.circle(card.x() + 34, card.y() + 14, 4), badgeColour);
            }
            Text.draw(g, name, card.x() + 46, card.y() + 14, Fonts.semibold(10.5f), uiCtx.theme.text);
            Text.draw(g, uiCtx.tr(account == null ? "sidebar.sign_in" : "sidebar.account_hint"),
                    card.x() + 46, card.y() + 29, Fonts.ui(8.5f),
                    account == null ? uiCtx.theme.accent : uiCtx.theme.textMuted);
            Text.draw(g, uiCtx.tr("sidebar.version", "1.0.0", System.getProperty("java.specification.version", "21")),
                    18, baseHeight - 18, Fonts.ui(8.5f), uiCtx.theme.textMuted);
        }

        private void paintBrand(Graphics2D g) {
            Rect r = brandBounds;
            g.setPaint(new java.awt.GradientPaint(r.x(), r.y() + 2, Colors.awt(uiCtx.theme.accent),
                    r.x() + 34, r.y() + 36, Colors.awt(uiCtx.theme.accentAlt)));
            g.fill(new RoundRectangle2D.Float(r.x(), r.y() + 2, 34, 34, 10, 10));
            Icons.draw(g, "sparkles", r.x() + 8, r.y() + 9, 18, 0xFFFFFFFF, 1.7f);
            Text.draw(g, "AETHER", r.x() + 44, r.y() + 6, Fonts.tracked(Fonts.semibold(15), 0.04f),
                    uiCtx.theme.text);
            Text.draw(g, uiCtx.tr("app.tagline"), r.x() + 44, r.y() + 26, Fonts.ui(8), uiCtx.theme.textMuted);
        }

        private void paintHeader(Graphics2D g) {
            uiCtx.panel(g, new Rect(sidebar.w() - 1, -10, header.w() + 20, HEADER_HEIGHT + 10), 0, 1);
            Screen screen = screen();
            String title = screen == null ? "AETHER" : uiCtx.tr(screen.titleKey());
            String subtitle = screen == null ? "" : uiCtx.tr(screen.subtitleKey());
            Text.draw(g, title, header.x() + 20, 18, Fonts.semibold(19), uiCtx.theme.text);
            Text.draw(g, subtitle, header.x() + 20, 45, Fonts.ui(10), uiCtx.theme.textMuted);
            if (search.visible) search.paint(g, uiCtx);
            // Language pill.
            Shapes.fillRound(g, languageBounds.x(), languageBounds.y(), languageBounds.w(), languageBounds.h(),
                    14, Colors.withAlpha(uiCtx.theme.light ? 0xFF000000 : 0xFFFFFFFF, langHover ? 30 : 18));
            Shapes.strokeRound(g, languageBounds.x() + 0.5f, languageBounds.y() + 0.5f,
                    languageBounds.w() - 1, languageBounds.h() - 1, 14, 1,
                    Colors.withAlpha(uiCtx.theme.light ? 0xFF000000 : 0xFFFFFFFF, 26));
            Text.drawCentered(g, app.loc.language() == Localizer.Language.EN_US ? "EN" : "DE",
                    languageBounds.centerX(), languageBounds.centerY() - 6, Fonts.semibold(10),
                    uiCtx.theme.text);
            // Account chip.
            Shapes.fillRound(g, accountBounds.x(), accountBounds.y(), accountBounds.w(), accountBounds.h(), 16,
                    Colors.withAlpha(uiCtx.theme.light ? 0xFF000000 : 0xFFFFFFFF, accountHover ? 26 : 14));
            AccountStore.Account headerAccount = app.accounts.selected();
            String name = headerAccount == null ? uiCtx.tr("sidebar.sign_in") : headerAccount.name;
            Text.drawCentered(g, name.length() > 9 ? name.substring(0, 8) + "…" : name,
                    accountBounds.centerX(), accountBounds.centerY() - 6, Fonts.ui(9),
                    headerAccount == null ? uiCtx.theme.accent : uiCtx.theme.textSecondary);
            close.paint(g, uiCtx);
            maximise.paint(g, uiCtx);
            minimize.paint(g, uiCtx);
        }

        private void paintBusy(Graphics2D g) {
            if (!app.taskRunning) return;
            Rect bar = new Rect(0, 0, baseWidth, 2);
            g.setColor(Colors.awt(Colors.withAlpha(uiCtx.theme.accent, 60)));
            g.fillRect(0, 0, baseWidth, 2);
            float phase = (busyPhase % 1.6f) / 1.6f;
            g.setColor(Colors.awt(uiCtx.theme.accent));
            g.fillRect(Math.round(phase * baseWidth), 0, Math.round(baseWidth * 0.3f), 2);
        }
    }

    /* ------------------------------------------------------------------ nav item */

    private final class NavItem {
        final String id;
        final String labelKey;
        final String icon;
        Rect bounds = Rect.EMPTY;
        float hover;
        float active;

        NavItem(String id, String labelKey, String icon) {
            this.id = id;
            this.labelKey = labelKey;
            this.icon = icon;
        }

        void update(float dt, Point mouse) {
            hover += ((activeTarget(mouse) ? 1 : 0) - hover) * Math.min(1, dt * 16);
            active += ((id.equals(currentId) ? 1 : 0) - active) * Math.min(1, dt * 14);
        }

        private boolean activeTarget(Point mouse) {
            return mouse != null && bounds.contains(mouse.x, mouse.y);
        }

        void paint(Graphics2D g, UiContext ctx) {
            float h = bounds.h();
            int text = uiCtx.theme.textSecondary;
            if (active > 0.02f) {
                Shapes.fillRound(g, bounds.x(), bounds.y(), bounds.w(), h, 10,
                        Colors.withAlpha(uiCtx.theme.accent, Math.round(30 * active + 20 * hover)));
                Shapes.fillRound(g, bounds.x() + 2, bounds.y() + 9, 3, h - 18, 1.5f,
                        Colors.withAlpha(uiCtx.theme.accent, Math.round(220 * active)));
                text = Colors.mix(uiCtx.theme.textSecondary, uiCtx.theme.text, active);
            } else if (hover > 0.02f) {
                Shapes.fillRound(g, bounds.x(), bounds.y(), bounds.w(), h, 10,
                        Colors.withAlpha(uiCtx.theme.light ? 0xFF000000 : 0xFFFFFFFF, Math.round(16 * hover)));
            }
            int iconColour = Colors.mix(uiCtx.theme.textSecondary, uiCtx.theme.accent, active);
            Icons.draw(g, icon, bounds.x() + 12, bounds.centerY() - 9, 18, iconColour, 1.6f);
            Text.draw(g, uiCtx.tr("nav." + labelKey), bounds.x() + 42, bounds.centerY() - 6,
                    Fonts.ui(11.5f), text);
            if (id.equals("friends")) {
                int pending = app.friends.pending().size();
                if (pending > 0) {
                    Shapes.fillRound(g, bounds.right() - 30, bounds.centerY() - 8, 20, 16, 8,
                            uiCtx.theme.danger);
                    Text.drawCentered(g, Integer.toString(pending), bounds.right() - 20,
                            bounds.centerY() - 5, Fonts.semibold(8), 0xFFFFFFFF);
                }
            } else if (id.equals("downloads")) {
                int activeDownloads = app.downloads.activeCount();
                if (activeDownloads > 0) {
                    Shapes.fillRound(g, bounds.right() - 32, bounds.centerY() - 8, 22, 16, 8,
                            Colors.withAlpha(uiCtx.theme.accent, 60));
                    Text.drawCentered(g, Integer.toString(activeDownloads), bounds.right() - 21,
                            bounds.centerY() - 5, Fonts.semibold(8), uiCtx.theme.accent);
                }
            }
        }
    }

    /* ------------------------------------------------------------------ onboarding */

    private final class WelcomeModal extends Modal {
        private final TextButton start;
        private final TextButton english;
        private final TextButton german;
        private final TextButton account;

        WelcomeModal() {
            super("welcome.title");
            start = new TextButton("welcome.start", TextButton.Variant.PRIMARY, () -> {
                app.config.firstRun = false;
                app.configStore.saveSoon();
                requestClose();
                navigate("versions");
            });
            account = new TextButton("welcome.account", TextButton.Variant.GHOST, () -> {
                app.config.firstRun = false;
                app.configStore.saveSoon();
                requestClose();
                navigate("account");
            });
            english = new TextButton("language.en_us", TextButton.Variant.GHOST,
                    () -> app.setLanguage(Localizer.Language.EN_US));
            german = new TextButton("language.de_de", TextButton.Variant.GHOST,
                    () -> app.setLanguage(Localizer.Language.DE_DE));
            english.fontSize(11);
            german.fontSize(11);
            add(start, account, english, german);
        }

        @Override
        protected float preferredWidth() {
            return 560;
        }

        @Override
        protected float preferredHeight() {
            return 390;
        }

        @Override
        protected void layoutContent(Rect content) {
            english.bounds = new Rect(content.x(), content.y() + 160, 140, 32);
            german.bounds = new Rect(content.x() + 148, content.y() + 160, 140, 32);
            start.bounds = new Rect(content.x(), content.bottom() - 38, 180, 38);
            account.bounds = new Rect(content.x() + 190, content.bottom() - 38, 170, 38);
        }

        @Override
        protected void paintContent(Graphics2D g, UiContext ctx, Rect content) {
            ctx.glow(g, new Rect(content.x(), content.y(), content.w(), 120), 0.6f);
            float y = content.y() + 4;
            for (String line : Modals.wrap(ctx, ctx.tr("welcome.body"), content.w() - 10, 11.5f)) {
                ctx.text(g, line, content.x(), y, 11.5f, ctx.theme.textSecondary);
                y += 18;
            }
            ctx.textKey(g, "welcome.language", content.x(), content.y() + 140, 10, ctx.theme.textMuted);
            String note = ctx.tr("welcome.note");
            ctx.text(g, note, content.x(), content.y() + 206, 9.5f, ctx.theme.textMuted);
        }
    }
}
