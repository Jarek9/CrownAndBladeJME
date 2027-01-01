package com.crownandblade.ui;

import com.crownandblade.Main;
import com.crownandblade.audio.Soundtrack;
import com.crownandblade.audio.Sfx;
import com.crownandblade.core.Campaign;
import com.jme3.audio.AudioNode;
import com.crownandblade.core.Config;
import com.crownandblade.core.I18n;
import com.crownandblade.core.Quality;
import com.crownandblade.core.ScreenManager;
import com.jme3.app.Application;
import com.jme3.app.SimpleApplication;
import com.jme3.app.state.BaseAppState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.simsilica.lemur.Axis;
import com.simsilica.lemur.Button;
import com.simsilica.lemur.Command;
import com.simsilica.lemur.Container;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;
import com.simsilica.lemur.component.SpringGridLayout;
import java.io.File;
import java.util.Locale;

/**
 * Title screen: procedural banner, main menu and a language selector.
 *
 * Owns a single node under guiNode, so cleanup is one removeFromParent call.
 * Submenus replace the current panel instead of stacking, which keeps mouse
 * picking unambiguous.
 *
 * Switching language rebuilds the whole screen - simpler and less error prone
 * than walking the tree to retext every control. The banner seed is carried
 * into the new instance so the title keeps its colours across the rebuild.
 */
public class TitleState extends BaseAppState {

    public static final String TITLE_TEXT = "CROWN AND|BLADE";
    private static final int SLOTS = 4;

    private static final ColorRGBA LANG_ON = new ColorRGBA(1.00f, 0.88f, 0.55f, 1f);
    private static final ColorRGBA LANG_OFF = new ColorRGBA(0.62f, 0.62f, 0.62f, 1f);
    /**
     * Screen fraction below which panels must not reach - language row lives
     * there.
     */
    private static final float PANEL_TOP = 0.56f;
    private static final float PANEL_FLOOR = 0.20f;

    private final long bannerSeed;

    private Node ui;
    private Container panel;
    private Label status;
    private java.util.List<String> licensePages;
    private int licensePage;
    private float width, height, fontSize;

    public TitleState() {
        this(System.nanoTime());
    }

    public TitleState(long bannerSeed) {
        this.bannerSeed = bannerSeed;
    }

    @Override
    protected void initialize(Application app) {
        width = app.getCamera().getWidth();
        height = app.getCamera().getHeight();
        UiStyle.fit(height);
        fontSize = Math.max(16f, height * 0.026f);

        ui = new Node("title-ui");
        ((SimpleApplication) app).getGuiNode().attachChild(ui);
        backdrop = new TitleBackdrop(app.getAssetManager(), width, height, bannerSeed);
        ui.attachChild(backdrop.node());

        Geometry banner = TitleBanner.build(app.getAssetManager(), TITLE_TEXT,
                height * 0.115f, bannerSeed);
        banner.setLocalTranslation(width * 0.5f, height * 0.74f, 0f);
        ui.attachChild(banner);

        status = new Label("");
        Type.set(status, fontSize * 0.8f);
        status.setColor(new ColorRGBA(0.85f, 0.78f, 0.55f, 1f));
        ui.attachChild(status);
        setStatus("");

        buildLanguageRow();
        showMainMenu();

        // Composed on first entry to the title screen, which costs a fraction
        // of a second once rather than lengthening application startup.
        Soundtrack.play(Soundtrack.Mood.TITLE);
    }

    // ---------------------------------------------------------------- menus
    private void showMainMenu() {
        Container c = newPanel();
        addButton(c, StatIcons.Icon.LOYALTY, I18n.get("btn.newgame"), src -> onNewGame());
        addButton(c, StatIcons.Icon.SCROLL, I18n.get("btn.loadgame"), src -> showLoadMenu());
        addButton(c, StatIcons.Icon.HORN, I18n.get("btn.sound"), src -> showSoundMenu());
        addButton(c, StatIcons.Icon.STAR, I18n.get("btn.graphics"), src -> showGraphicsMenu());
        addButton(c, StatIcons.Icon.DOOR, I18n.get("btn.closegame"), src -> getApplication().stop());
        addButton(c, StatIcons.Icon.BOOK, I18n.get("btn.licenses"), src -> showLicenses());
        place(c);
        setStatus("");
    }

    /** Effects and music volume, each stepped by a tenth and wrapping. */
    private void showSoundMenu() {
        Container c = newPanel();
        int fx = Math.round(Sfx.rawVolume() * 100f);
        int mu = Math.round(Soundtrack.volume() * 100f);
        addButton(c, StatIcons.Icon.HORN, I18n.get("btn.sfxvolume", fx), src -> {
            Sfx.setVolume(step(Sfx.rawVolume()));
            Config.set(Config.KEY_VOLUME, Float.toString(Sfx.rawVolume()));
            Config.save();
            Sfx.play(Sfx.Cue.CHOP);
            showSoundMenu();
        });
        addButton(c, StatIcons.Icon.NOTE, I18n.get("btn.musicvolume", mu), src -> {
            Soundtrack.setVolume(step(Soundtrack.volume()));
            Config.save();
            showSoundMenu();
        });
        addButton(c, StatIcons.Icon.BACK, I18n.get("btn.back"), src -> showMainMenu());
        place(c);
        setStatus("");
    }

    /** How fine the picture is, and whether frames are counted. */
    private void showGraphicsMenu() {
        Container c = newPanel();
        addButton(c, StatIcons.Icon.STAR, Quality.label(), src -> {
            Quality.next();
            showGraphicsMenu();
        });
        addButton(c, StatIcons.Icon.AGE, I18n.get(Quality.counted() ? "gfx.counter.on" : "gfx.counter.off"), src -> {
            Quality.count(!Quality.counted());
            showGraphicsMenu();
        });
        addButton(c, StatIcons.Icon.BACK, I18n.get("btn.back"), src -> showMainMenu());
        place(c);
        setStatus("");
    }

    private static float step(float v) {
        float next = Math.round(v * 10f + 1f) / 10f;
        return next > 1.001f ? 0f : next;
    }

    private void showLoadMenu() {
        Container c = newPanel();
        for (int i = 1; i <= SLOTS; i++) {
            final int slot = i;
            String key = saveFile(slot).exists() ? "btn.slot" : "btn.slot.empty";
            addButton(c, StatIcons.Icon.SCROLL, I18n.get(key, slot), src -> onLoadSlot(slot));
        }
        addButton(c, StatIcons.Icon.BACK, I18n.get("btn.back"), src -> showMainMenu());
        place(c);
        setStatus("");
    }

    private void showLicenses() {
        if (licensePages == null) {
            // A monospace-ish estimate: the bundled font averages about half
            // the point size per glyph. Being a few columns out only changes
            // where lines wrap, never whether the text fits.
            float glyph = fontSize * 0.62f * 0.5f;
            int columns = (int) (width * 0.62f / glyph);
            // Rows are derived from the space that is actually free between
            // the panel anchor and the language row, minus the header and the
            // navigation strip. Guessing a row count instead is what let the
            // panel grow down over the language buttons.
            float available = height * (PANEL_TOP - PANEL_FLOOR)
                    - fontSize * 2.6f;
            int rows = (int) (available / (fontSize * 0.62f * 1.25f));
            licensePages = LicenseText.pages(columns, rows);
            licensePage = 0;
        }
        showLicensePage();
    }

    private void showLicensePage() {
        Container c = newPanel();

        Label header = c.addChild(new Label("Crown and Blade " + Main.VERSION));
        Type.set(header, fontSize * 0.8f);

        Label text = c.addChild(new Label(licensePages.get(licensePage)));
        Type.set(text, fontSize * 0.62f);

        Container nav = c.addChild(new Container(
                new SpringGridLayout(Axis.X, Axis.Y)));
        nav.setBackground(null);
        addButton(nav, StatIcons.Icon.PREV, I18n.get("btn.prev"), src -> turnLicensePage(-1));
        Label counter = nav.addChild(new Label("  "
                + I18n.get("lic.page", licensePage + 1, licensePages.size()) + "  "));
        Type.set(counter, fontSize * 0.7f);
        addButton(nav, StatIcons.Icon.NEXT, I18n.get("btn.next"), src -> turnLicensePage(1));
        addButton(nav, StatIcons.Icon.BACK, I18n.get("btn.back"), src -> showMainMenu());

        place(c);
        setStatus("");
    }

    private void turnLicensePage(int delta) {
        int next = licensePage + delta;
        if (next < 0 || next >= licensePages.size()) {
            return;
        }
        licensePage = next;
        showLicensePage();
    }

    /**
     * Row of language codes in the lower part of the screen.
     */
    private void buildLanguageRow() {
        Container row = new Container(new SpringGridLayout(Axis.X, Axis.Y));
        for (String code : I18n.LANGUAGES) {
            final String lang = code;
            Button b = row.addChild(new Button(code.toUpperCase(Locale.ROOT)));
            Type.set(b, fontSize * 0.75f);
            UiStyle.decorate(b);
            b.setInsets(UiStyle.insets(4f, 12f, 4f, 12f));
            b.setColor(code.equals(I18n.language()) ? LANG_ON : LANG_OFF);
            b.addCommands(Button.ButtonAction.HighlightOn, src -> Sfx.play(Sfx.Cue.HOVER));
            b.addClickCommands(src -> {
                Sfx.play(Sfx.Cue.CLICK);
                onLanguage(lang);
            });
        }
        Vector3f pref = row.getPreferredSize();
        row.setLocalTranslation(width * 0.5f - pref.x * 0.5f, height * 0.06f + pref.y, 5f);
        ui.attachChild(row);
    }

    // ------------------------------------------------------------- commands
    private void onLanguage(String code) {
        if (code.equals(I18n.language())) {
            return;
        }
        I18n.setLanguage(code);
        Config.set(Config.KEY_LANGUAGE, code);
        // Rebuild with the same banner seed so only the words change.
        getStateManager().getState(ScreenManager.class).switchTo(new TitleState(bannerSeed));
    }

    private void onNewGame() {
        Campaign c = Campaign.fresh();
        c.setSlot(Campaign.freeSlot(SLOTS));
        c.save(Campaign.slotFile(c.slot()));
        getStateManager().getState(ScreenManager.class).switchTo(new WorldMapState(c));
    }

    private void onLoadSlot(int slot) {
        if (!saveFile(slot).exists()) {
            setStatus(I18n.get("msg.slotempty", slot));
            return;
        }
        Campaign c = Campaign.load(saveFile(slot));
        if (c == null) {
            setStatus(I18n.get("msg.loadfailed", slot));
            return;
        }
        c.setSlot(slot);
        // A battle saved in this slot is resumed where it was left.
        com.crownandblade.world.Snapshot battle = com.crownandblade.world.Snapshot.read(Campaign.battleFile(slot));
        if (battle != null) {
            getStateManager().getState(ScreenManager.class)
                    .switchTo(new BattleState(c, battle.region, battle));
            return;
        }
        getStateManager().getState(ScreenManager.class).switchTo(new WorldMapState(c));
    }

    private static File saveFile(int slot) {
        return Campaign.slotFile(slot);
    }

    // -------------------------------------------------------------- helpers
    private Container newPanel() {
        if (panel != null) {
            panel.removeFromParent();
        }
        Container c = new Container();
        c.setBackground(MenuPlaque.background());
        return c;
    }

    /**
     * A menu button with its pictogram in front of the word, like the
     * orders on the battle dock, and every button in a column the same width.
     */
    private Button addButton(Container c, StatIcons.Icon icon, String text, Command<Button> action) {
        Button b = addButton(c, text, action);
        float size = Math.round(fontSize * 1.25f);
        com.simsilica.lemur.component.IconComponent pic = new com.simsilica.lemur.component.IconComponent(
                StatIcons.texture(icon, size), new com.jme3.math.Vector2f(1f, 1f),
                UiStyle.px(8f), 0f, 0.1f, false);
        pic.setHAlignment(com.simsilica.lemur.HAlignment.Left);
        pic.setVAlignment(com.simsilica.lemur.VAlignment.Center);
        b.setIcon(pic);
        b.setTextHAlignment(com.simsilica.lemur.HAlignment.Left);
        // Lemur sizes the button for icon and text but not the gap between
        // them, so the width is padded by it.
        Vector3f pref = b.getPreferredSize();
        float least = fontSize * 10.5f;
        b.setPreferredSize(new Vector3f(Math.max(least, pref.x + UiStyle.px(14f)), pref.y, pref.z));
        return b;
    }

    private Button addButton(Container c, String text, Command<Button> action) {
        Button b = c.addChild(new Button(text));
        Type.set(b, fontSize);
        UiStyle.decorate(b);
        b.addCommands(Button.ButtonAction.HighlightOn, src -> Sfx.play(Sfx.Cue.HOVER));
        b.addClickCommands(src -> Sfx.play(Sfx.Cue.CLICK));
        b.addClickCommands(action);
        return b;
    }

    /**
     * Centres the panel horizontally and hangs it below the banner.
     */
    private void place(Container c) {
        Vector3f pref = c.getPreferredSize();
        // Anchor the top edge: Lemur lays out downward, so a taller submenu
        // grows into empty space instead of climbing into the title.
        c.setLocalTranslation(width * 0.5f - pref.x * 0.5f, height * PANEL_TOP, 5f);
        ui.attachChild(c);
        panel = c;
    }

    private void setStatus(String text) {
        status.setText(text);
        Vector3f pref = status.getPreferredSize();
        status.setLocalTranslation(width * 0.5f - pref.x * 0.5f, height * 0.14f, 5f);
    }

    private TitleBackdrop backdrop;

    @Override
    public void update(float tpf) {
        if (backdrop != null) {
            backdrop.update(tpf);
        }
    }

    @Override
    protected void cleanup(Application app) {
        if (ui != null) {
            ui.removeFromParent();
            ui = null;
        }
        panel = null;
        status = null;
    }

    @Override
    protected void onEnable() {
    }

    @Override
    protected void onDisable() {
    }
}
