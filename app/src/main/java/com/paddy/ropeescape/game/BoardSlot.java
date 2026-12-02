package com.paddy.ropeescape.game;

import com.paddy.ropeescape.physics.Vector3;

public class BoardSlot {
    public int row;
    public int col;
    public String key;
    public final Vector3 worldPos = new Vector3();
    public boolean isOccupied = false;
    public Anchor currentAnchor = null;

    public BoardSlot(int row, int col) {
        this.row = row;
        this.col = col;
        this.key = row + "," + col;
    }

    public void setWorldPos(float x, float y, float z) {
        this.worldPos.set(x, y, z);
    }
}