package com.crownandblade.ui;

import com.crownandblade.audio.Sfx;
import com.crownandblade.core.I18n;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.simsilica.lemur.Axis;
import com.simsilica.lemur.Button;
import com.simsilica.lemur.Container;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.component.SpringGridLayout;
import java.util.function.Consumer;

/**
 * The captain's orders, as a row of buttons along the bottom of the screen.
 *
 * Every button has a key, and the key is printed on it: the mouse is for
 * pointing at the map, and a player who has to look down at a bar to issue a
 * routine order has stopped looking at the battle.
 */
public final class CommandBar {

    public enum Command {
        CAMP("cmd.camp", "C", 0),
        RECRUIT("cmd.recruit", "R", 0),
        FOOD("cmd.food", "G", 0),
        ARMS("cmd.arms", "E", 0),
        TRADE("cmd.trade", "T", 0),
        PIGEON("cmd.pigeon", "O", 0),
        PASSIVE("cmd.passive", "1", 1),
        NEUTRAL("cmd.neutral", "2", 1),
        AGGRESSIVE("cmd.aggressive", "3", 1),
        PROMOTE("cmd.promote", "P", 1),
        MERGE("cmd.merge", "J", 1),
        NEXT("cmd.next", "Tab", 1),
        FIND("cmd.find", "H", 1);

        final String key;
        final String hotkey;
        /** Upper row: dealings; lower row: how the band behaves and who leads it. */
        final int row;

        Command(String key, String hotkey, int row) {
            this.key = key;
            this.hotkey = hotkey;
            this.row = row;
        }
    }

    private final Container bar;
    private final Node parent;

    public CommandBar(Node parent, float screenWidth, float y, float fontSize, Consumer<Command> action) {
        this.parent = parent;
        bar = new Container(new SpringGridLayout(Axis.Y, Axis.X));
        bar.setInsets(new Insets3f(4f, 4f, 4f, 4f));
        int[] columns = new int[2];
        for (Command c : Command.values()) {
            Button b = bar.addChild(new Button(I18n.get(c.key) + " [" + c.hotkey + "]"),
                    c.row, columns[c.row]++);
            b.setFontSize(fontSize);
            b.setInsets(new Insets3f(6f, 12f, 6f, 12f));
            UiStyle.decorate(b);
            b.addClickCommands(src -> {
                Sfx.play(Sfx.Cue.CLICK);
                action.accept(c);
            });
        }
        Vector3f size = bar.getPreferredSize();
        bar.setLocalTranslation((screenWidth - size.x) * 0.5f, y + size.y, 8f);
        parent.attachChild(bar);
    }

    public float height() {
        return bar.getPreferredSize().y;
    }

    /** Shows or hides the buttons; the hotkeys work either way. */
    public void setVisible(boolean visible) {
        if (visible && bar.getParent() == null) {
            parent.attachChild(bar);
        } else if (!visible) {
            bar.removeFromParent();
        }
    }

    public boolean isVisible() {
        return bar.getParent() != null;
    }

    public void detach() {
        bar.removeFromParent();
    }
}
