package com.crownandblade.render;

import com.crownandblade.render.bake.Figure;
import com.jme3.scene.Mesh;

/**
 * What is to be seen of someone or something at one moment.
 *
 * For people: who he is, what he holds, what he is at and how far he has got
 * with it. For a thing: how it is drawn. Neither is a picture; Beasts and
 * Sprites make solids of them.
 */
public final class Frame {

    /** Null for a thing. */
    Figure.Body body;
    Figure.Item item;
    Figure.Anim anim;
    /** The picture of the animation, and the way he is turned, in sixteenths as View.facing takes them. */
    int moment, turned;

    /** Null for people. */
    Sprites.Draw draw;
    boolean gathersSnow, shades;
    /** Made when it is wanted, from close by, from farther off and from far off. */
    final Mesh[] solid = new Mesh[3];

    /** How far it reaches on the screen from where it stands, in units of its own, for picking. */
    public final float hitLeft, hitRight, hitBottom, hitTop;

    private Frame(float wide, float high) {
        hitLeft = -wide;
        hitRight = wide;
        hitBottom = -0.12f;
        hitTop = high;
    }

    static Frame person(Figure.Body body, Figure.Item item, Figure.Anim anim, int moment, int turned) {
        float k = (float) body.scale;
        boolean low = anim == Figure.Anim.SIT || anim == Figure.Anim.SQUAT || anim == Figure.Anim.SLEEP || anim == Figure.Anim.LOUNGE;
        Frame f = new Frame((anim.falls() ? 0.75f : 0.36f) * k, (anim.falls() || low ? 0.95f : 1.48f) * k);
        f.body = body;
        f.item = item;
        f.anim = anim;
        f.moment = moment;
        f.turned = turned;
        return f;
    }

    /** @param halfX how far it reaches to a side at most, and {@code maxY} up: both rather more than it does */
    static Frame thing(Sprites.Draw draw, float halfX, float maxY, boolean gathersSnow, boolean shades) {
        Frame f = new Frame(0.62f * halfX, 0.62f * maxY);
        f.draw = draw;
        f.gathersSnow = gathersSnow;
        f.shades = shades;
        return f;
    }
}
