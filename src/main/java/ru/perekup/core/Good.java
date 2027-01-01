package ru.perekup.core;

/** Описание товара из конфига. */
public class Good {
    public String id, name;
    public Category category;
    public Rarity rarity;
    public int price;      // базовая (реальная) цена
    public int minBuy;     // ниже этой цены товар не продают
    public int maxSell;    // дороже этого никто не купит
    public int model;      // custom_model_data (номер текстуры)

    public Good() {}

    Good(int model, String id, String name, Category c, Rarity r, int price) {
        this.model = model; this.id = id; this.name = name; this.category = c; this.rarity = r;
        this.price = price; this.minBuy = price * 55 / 100; this.maxSell = price * 160 / 100;
    }
}
