package com.morleman.microtron.items;

import com.morleman.microtron.models.Player;

import javafx.scene.paint.Color;

/**
 * Freeze item field item.
 * Creates a temporary area that freezes enemy players.</p>
 */
public class FreezeItemField extends Item {

    static final double RADIUS = 12.0;

    public FreezeItemField(double x, double y) {
        super(x, y, RADIUS);
    }

    @Override
    public void apply(Player player) {}

    @Override
    public Color getColor() {
        return Color.web("#7EDBFF");
    }

    @Override
    public String getLabel() {
        return "FR";
    }
}

