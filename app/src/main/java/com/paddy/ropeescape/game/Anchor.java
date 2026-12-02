package com.paddy.ropeescape.game;

import android.graphics.Color;
import com.paddy.ropeescape.physics.Vector3;

public class Anchor {
    public String id;
    public boolean fixed;
    public BoardSlot currentSlot;
    public final Vector3 worldPos = new Vector3();
    public int colorHex;
    public float radius = 0.22f;
    public boolean lifted = false;

    private final float[] rgba = new float[4];

    public Anchor(String id, boolean fixed, int colorHex) {
        this.id = id;
        this.fixed = fixed;
        this.colorHex = colorHex;

        float r = Color.red(colorHex) / 255.0f;
        float g = Color.green(colorHex) / 255.0f;
        float b = Color.blue(colorHex) / 255.0f;
        float a = Color.alpha(colorHex) / 255.0f;
        rgba[0] = r;
        rgba[1] = g;
        rgba[2] = b;
        rgba[3] = (a == 0f) ? 1.0f : a;
    }

    public void setSlot(BoardSlot slot) {
        if (currentSlot != null) {
            currentSlot.isOccupied = false;
            currentSlot.currentAnchor = null;
        }
        currentSlot = slot;
        if (slot != null) {
            slot.isOccupied = true;
            slot.currentAnchor = this;
            worldPos.set(slot.worldPos);
        }
    }

    public boolean isFixed() {
        return fixed;
    }

    public boolean isLifted() {
        return lifted;
    }

    public float[] getColorRGBA() {
        return rgba;
    }
}