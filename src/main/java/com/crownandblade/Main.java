package com.crownandblade;

import com.crownandblade.audio.Ambience;
import com.crownandblade.audio.Sfx;
import com.crownandblade.audio.Soundtrack;
import com.crownandblade.core.Config;
import com.crownandblade.core.I18n;
import com.crownandblade.core.ScreenManager;
import com.crownandblade.ui.Cursors;
import com.crownandblade.ui.TitleState;
import com.crownandblade.ui.UiStyle;
import com.jme3.app.SimpleApplication;
import com.jme3.app.state.AppState;
import com.jme3.system.AppSettings;
import com.simsilica.lemur.GuiGlobals;
import com.simsilica.lemur.style.BaseStyles;
import java.awt.Dimension;
import java.awt.DisplayMode;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.io.File;

public class Main extends SimpleApplication {

    public static final String GAME_NAME = "Crown and Blade";
    public static final String VERSION = "0.1.0";

    private ScreenManager screens;

    /**
     * Empty state list: no stats overlay, no flyCam, no debug keys.
     */
    public Main() {
        super(new AppState[0]);
    }

    public static void main(String[] args) {
        Config.load();

        GraphicsDevice device = GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getDefaultScreenDevice();
        DisplayMode mode = device.getDisplayMode();
        boolean fullscreen = Boolean.parseBoolean(Config.get(Config.KEY_FULLSCREEN, "true"))
                && device.isFullScreenSupported();

        AppSettings settings = new AppSettings(true);
        settings.setTitle(GAME_NAME);
        settings.setResolution(mode.getWidth(), mode.getHeight());
        if (mode.getBitDepth() > 0) {
            settings.setBitsPerPixel(mode.getBitDepth());
        }
        if (mode.getRefreshRate() > 0) {
            settings.setFrequency(mode.getRefreshRate());
        }
        settings.setFullscreen(fullscreen);
        settings.setResizable(!fullscreen);
        settings.setVSync(true);

        Main app = new Main();
        app.setSettings(settings);
        app.setShowSettings(false);
        app.setPauseOnLostFocus(false);
        app.start();
    }

    @Override
    public void simpleInitApp() {
        Config.load();
        I18n.init(Config.get(Config.KEY_LANGUAGE, null));
        Sfx.setVolume(Float.parseFloat(Config.get(Config.KEY_VOLUME, "0.7")));
        // Score, effects and ambient beds are all synthesised; start that
        // work now so it is done before anybody needs to hear it.
        stateManager.attach(new Soundtrack());
        Sfx.warm();
        Ambience.prepare();
        // SimpleApplication binds Escape to quit. The game needs Escape for
        // "back", so the built-in mapping goes before anything else claims it.
        if (inputManager.hasMapping(INPUT_MAPPING_EXIT)) {
            inputManager.deleteMapping(INPUT_MAPPING_EXIT);
        }

        GuiGlobals.initialize(this);
        com.crownandblade.ui.Type.install(assetManager);
        UiStyle.fit(cam.getHeight());
        UiStyle.install(GuiGlobals.getInstance());
        // Lemur's keyboard focus navigation turns Space and Enter into "press
        // the focused button" and the arrows and Tab into moving focus. The
        // game uses all of those keys itself, so a button clicked a moment
        // earlier fired again on every pause. The game is mouse and hotkey
        // driven; the navigation goes.
        GuiGlobals.getInstance().getFocusNavigationState().setEnabled(false);
        GuiGlobals.getInstance().getInputMapper()
                .deactivateGroup(com.simsilica.lemur.focus.FocusNavigationFunctions.UI_NAV);
        inputManager.setCursorVisible(true);
        inputManager.setMouseCursor(Cursors.sword(cam.getHeight() / 1080f));

        // Until update230 people and things were pictures, painted at the first
        // start and kept here: half a gigabyte that nothing reads any more.
        new File(dataDir(), "sprites.cache").delete();
        new File(dataDir(), "sprites.cache.tmp").delete();

        screens = new ScreenManager();
        stateManager.attach(screens);
        screens.switchTo(new TitleState());
    }

    public ScreenManager screens() {
        return screens;
    }

    /**
     * Saves, campaign progress and settings live here.
     */
    public static File dataDir() {
        String appData = System.getenv("APPDATA");
        File dir = (appData != null)
                ? new File(appData, "CrownAndBlade")
                : new File(System.getProperty("user.home"), ".crownandblade");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }
}
