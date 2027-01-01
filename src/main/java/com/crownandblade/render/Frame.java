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

    /** The sheet it is from and its place there; see Sprites. Null until it is registered. */
    String sheet;
    int index;

    public final int page;
    public final float u0, v0, u1, v1;
    /** Quad extents of the body, its contour included. */
    public final float left, right, bottom, top;
    /** Extents of the body alone, for picking: a shadow is not a target. */
    public final float hitLeft, hitRight, hitBottom, hitTop;

    /**
     * Half the depth of ground the thing stands on, and how far its shadow
     * reaches beyond that; both in world units. See Sprite.vert.
     */
    public final float foot, reach;

    /** The shadow, a picture of its own on a page of its own; no page when it casts none. */
    public final int shadowPage;
    public final float su0, sv0, su1, sv1;
    public final float shadowLeft, shadowRight, shadowBottom, shadowTop;

    /** @param shadow its place on the page, u0 v0 u1 v1, then its extents, left right bottom top; null for none */
    Frame(int page, float u0, float v0, float u1, float v1,
          float left, float right, float bottom, float top,
          float hitLeft, float hitRight, float hitBottom, float hitTop, float foot,
          int shadowPage, float[] shadow) {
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
        boolean casts = shadow != null && shadowPage >= 0;
        this.shadowPage = casts ? shadowPage : -1;
        su0 = casts ? shadow[0] : 0f;
        sv0 = casts ? shadow[1] : 0f;
        su1 = casts ? shadow[2] : 0f;
        sv1 = casts ? shadow[3] : 0f;
        shadowLeft = casts ? shadow[4] : 0f;
        shadowRight = casts ? shadow[5] : 0f;
        shadowBottom = casts ? shadow[6] : 0f;
        shadowTop = casts ? shadow[7] : 0f;
        this.reach = Math.max(0.15f, Math.max(right, shadowRight) / 0.90f - foot);
    }
}
