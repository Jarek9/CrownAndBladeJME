package com.crownandblade.render;

/**
 * One baked image in the sprite atlas.
 *
 * Extents are in world units along the camera's screen axes, measured from
 * the anchor - the point of the model that stood on the ground at the origin
 * when it was baked, normally between the feet. Placing a frame is therefore
 * one position and no further arithmetic.
 */
public final class Frame {

    public final int page;
    public final float u0, v0, u1, v1;
    /** Quad extents, shadow included. */
    public final float left, right, bottom, top;
    /** Extents of the body alone, for picking: a shadow is not a target. */
    public final float hitLeft, hitRight, hitBottom, hitTop;

    /**
     * Half the depth of ground the thing stands on, and how far its shadow
     * reaches beyond that; both in world units. See Sprite.vert.
     */
    public final float foot, reach;

    Frame(int page, float u0, float v0, float u1, float v1,
          float left, float right, float bottom, float top,
          float hitLeft, float hitRight, float hitBottom, float hitTop, float foot) {
        this.page = page;
        this.u0 = u0;
        this.v0 = v0;
        this.u1 = u1;
        this.v1 = v1;
        this.left = left;
        this.right = right;
        this.bottom = bottom;
        this.top = top;
        this.hitLeft = hitLeft;
        this.hitRight = hitRight;
        this.hitBottom = hitBottom;
        this.hitTop = hitTop;
        this.foot = foot;
        // The painted shadow falls right and a little back: cos of its angle.
        this.reach = Math.max(0.15f, right / 0.90f - foot);
    }
}
