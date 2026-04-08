package com.morleman.microtron.models;

public class ShopItem {

    public enum Rarity {
        COMMON("#808080"),
        UNCOMMON("#00FF00"),
        RARE("#0000FF"),
        SUPER_RARE("#FFD700"),
        UNREAL("#FF0000");

        private final String colorHex;
        Rarity(String colorHex) { this.colorHex = colorHex; }
        public String getColorHex() { return colorHex; }
    }

    public enum Type {
        SKIN, SOUND
    }

    private final String id;
    private final String name;
    private final Type type;
    private final Rarity rarity;
    private final int price;

    public ShopItem(String id, String name, Type type, Rarity rarity, int price) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.rarity = rarity;
        this.price = price;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public Type getType() { return type; }
    public Rarity getRarity() { return rarity; }
    public int getPrice() { return price; }
}