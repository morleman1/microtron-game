package com.morleman.microtron.items;

import com.morleman.microtron.models.Player;

import javafx.scene.paint.Color;

/**
 * Creates a temporary area that slows enemy players
 */
public class SlowItemField extends Item {

    static final double RADIUS = 12.0;

    public SlowItemField(double x, double y) {
        super(x, y, RADIUS);
    }

    @Override
    public void apply(Player player) {}

    @Override
    public Color getColor() {
        return Color.web("#9B5CFF");
    }

    @Override
    public String getLabel() {
        return "SF";
    }
}
