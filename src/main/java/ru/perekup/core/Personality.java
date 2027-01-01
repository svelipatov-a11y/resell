package ru.perekup.core;

/** Характер покупателя: сколько готов заплатить (доля от оценки) и сколько терпит торг. */
public enum Personality {
    TOUGH("жёсткий торгаш", 0.85, 1.08, 4, "Здравствуйте. Дорого. Отдадите за {p}?"),
    NORMAL("обычный покупатель", 0.92, 1.18, 3, "Добрый день! Ещё актуально? Возьму за {p}."),
    GENEROUS("щедрый", 1.05, 1.32, 3, "Привет! Очень нужна эта вещь, {p} устроит?");

    final double min, max;
    final int patience;
    final String greeting;
    public final String title;

    Personality(String title, double min, double max, int patience, String greeting) {
        this.title = title; this.min = min; this.max = max; this.patience = patience; this.greeting = greeting;
    }
}
