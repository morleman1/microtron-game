package com.morleman.microtron.items;

import com.morleman.microtron.models.Player;

import javafx.scene.paint.Color;

/**
 * Shield item — grants the activating player a one-time trail phase-through
 */
public class ShieldItem extends Item {

    static final double RADIUS = 12.0;

    public ShieldItem(double x, double y) {
        super(x, y, RADIUS);
    }

    @Override
    public void apply(Player player) {
        player.activateShield();
    }

    @Override
    public Color getColor() { return Color.web("#00FFAA"); }

    @Override
    public String getLabel() { return "S"; }
}


