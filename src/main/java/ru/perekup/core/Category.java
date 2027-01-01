package ru.perekup.core;

/** Категории открываются по мере прогрессии (tier = нужный уровень). */
public enum Category {
    CLOTHES("Одежда", 0), FURNITURE("Мебель", 1), ELECTRONICS("Электроника", 2), COLLECTIBLES("Редкости", 3);

    public final String title;
    public final int tier;

    Category(String title, int tier) { this.title = title; this.tier = tier; }
}
