package ru.perekup.core;

/** Редкость: чем реже товар, тем реже он появляется на рынке и в ленте. */
public enum Rarity {
    COMMON("Обычный", 100), UNCOMMON("Нечастый", 55), RARE("Редкий", 22), EPIC("Эпический", 8);

    public final String title;
    public final int weight;

    Rarity(String title, int weight) { this.title = title; this.weight = weight; }
}
