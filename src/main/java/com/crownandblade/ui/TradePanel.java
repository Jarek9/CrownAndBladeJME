package com.crownandblade.ui;

import com.crownandblade.audio.Sfx;
import com.crownandblade.core.I18n;
import com.crownandblade.world.Faction;
import com.crownandblade.world.Settlement;
import com.crownandblade.world.Warband;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.simsilica.lemur.Button;
import com.simsilica.lemur.Container;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;
import java.util.function.Consumer;

/**
 * Bargaining with a village: arms for food, food for arms, and gifts.
 *
 * Trade is the peaceful half of Powermonger. A captain short of weapons buys
 * them where he cannot take them; one with spare arms turns them into rations;
 * and food given freely to an unaligned village is the slowest, kindest way to
 * win it.
 */
public final class TradePanel {

    private final Node parent;
    private final float screenWidth, screenHeight, fontSize;
    private final Consumer<String> report;

    private Container panel;
    private Label status;
    private Warband band;
    private Settlement village;
    private com.crownandblade.world.Settlements works;

    /** The region's villages, which know what each could build. */
    public void setWorks(com.crownandblade.world.Settlements works) {
        this.works = works;
    }

    private static final String[] WORKS = {"", "bridge", "causeway", "mill"};

    public TradePanel(Node parent, float screenWidth, float screenHeight, float fontSize,
                      Consumer<String> report) {
        this.parent = parent;
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        this.fontSize = fontSize;
        this.report = report;
    }

    public boolean isOpen() {
        return panel != null;
    }

    public void open(Warband band, Settlement village) {
        close();
        this.band = band;
        this.village = village;
        panel = new Container();
        panel.setInsets(new Insets3f(10f, 14f, 10f, 14f));
        Label title = panel.addChild(new Label(I18n.get("trade.title", village.name)));
        title.setFontSize(fontSize * 1.1f);
        status = panel.addChild(new Label(""));
        status.setFontSize(fontSize * 0.85f);
        button(I18n.get("trade.buy", Warband.ARMS_PRICE), () -> {
            if (band.buyArms(village)) {
                ok(I18n.get("trade.bought", village.name));
            } else {
                fail(I18n.get("trade.cannotbuy"));
            }
        });
        Settlement.Weapon made = village.speciality();
        String goods = I18n.get("order." + made.name().toLowerCase(java.util.Locale.ROOT), Settlement.ORDER);
        button(I18n.get("trade.order", goods, Settlement.orderPrice(made)), () -> {
            if (village.orderLeft > 0 || village.orderReady > 0) {
                fail(I18n.get("trade.orderbusy", village.name));
            } else if (band.food < Settlement.orderPrice(village.speciality())) {
                fail(I18n.get("trade.nofood"));
            } else if (band.orderArms(village)) {
                ok(I18n.get("trade.ordered", village.name));
            }
        });
        button(I18n.get("trade.sell", Warband.ARMS_RESALE), () -> {
            if (band.sellArms(village)) {
                ok(I18n.get("trade.sold", village.name));
            } else {
                fail(I18n.get("trade.cannotsell"));
            }
        });
        button(I18n.get("trade.boat", Warband.BOAT_PRICE), () -> {
            if (band.buyBoat(village)) {
                ok(I18n.get("trade.boughtboat", village.name, band.boats, band.boatsNeeded()));
            } else {
                fail(I18n.get("trade.noboat"));
            }
        });
        button(I18n.get("trade.cloaks", Warband.CLOAK_PRICE), () -> {
            int n = band.buyCloaks(village);
            if (n > 0) {
                ok(I18n.get("trade.boughtcloaks", n, village.name, band.cloaked(), band.strength()));
            } else {
                fail(I18n.get("trade.nocloaks"));
            }
        });
        if (works != null) {
            button(I18n.get("trade.works", Warband.WORKS_PRICE), () -> {
                if (band.food < Warband.WORKS_PRICE) {
                    fail(I18n.get("trade.nofood"));
                    return;
                }
                int kind = works.commission(village);
                if (kind == 0) {
                    fail(I18n.get("trade.noworks", village.name));
                    return;
                }
                band.food -= Warband.WORKS_PRICE;
                village.food += Warband.WORKS_PRICE;
                ok(I18n.get("trade.works." + WORKS[kind], village.name,
                        Math.round(works.worksProgress(village, kind) * 100f)));
            });
        }
        button(I18n.get("trade.gift", Warband.GIFT), () -> {
            Faction before = village.owner;
            if (band.food < Warband.GIFT) {
                fail(I18n.get("trade.nofood"));
                return;
            }
            boolean joined = band.gift(village);
            if (joined) {
                Sfx.play(Sfx.Cue.HORN);
                report.accept(I18n.get("msg.joined", village.name));
                close();
                return;
            }
            ok(before == band.faction ? I18n.get("trade.thanks", village.name)
                    : I18n.get("trade.goodwill", village.name,
                            Math.round(Math.min(1f, village.persuasion) * 100f)));
        });
        button(I18n.get("trade.close"), this::close);
        refresh();
        if (panel == null) {
            // The captain was out of reach after all: refresh closed it.
            return;
        }
        Vector3f size = panel.getPreferredSize();
        panel.setLocalTranslation((screenWidth - size.x) * 0.5f, screenHeight * 0.5f + size.y * 0.5f, 30f);
        parent.attachChild(panel);
    }

    private void button(String text, Runnable action) {
        Button b = panel.addChild(new Button(text));
        b.setFontSize(fontSize);
        UiStyle.decorate(b);
        b.addClickCommands(src -> {
            if (village != null && !band.canTrade(village)) {
                fail(I18n.get("trade.toofar"));
                return;
            }
            action.run();
            refresh();
        });
    }

    private void ok(String text) {
        Sfx.play(Sfx.Cue.TRADE);
        report.accept(text);
    }

    private void fail(String text) {
        Sfx.play(Sfx.Cue.HOVER);
        report.accept(text);
    }

    /** Re-reads both sides' stores; closes when the captain walks off. */
    public void refresh() {
        if (panel == null) {
            return;
        }
        if (!band.alive() || !band.canTrade(village)) {
            close();
            return;
        }
        status.setText(I18n.get("trade.status", Math.round(village.food), village.armsCount(),
                Math.round(village.wood), Math.round(band.food), band.storedArms())
                + "\n" + I18n.get("trade.woolstatus", Math.round(village.wool), band.cloaked(), band.strength()));
    }

    public void close() {
        if (panel != null) {
            panel.removeFromParent();
            panel = null;
        }
        village = null;
    }
}
