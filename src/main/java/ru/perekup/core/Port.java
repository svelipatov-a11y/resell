package ru.perekup.core;

import java.util.List;
import java.util.UUID;

/** Всё, что ядру нужно от Minecraft. Благодаря этому экономику можно тестировать без игры. */
public interface Port {
    enum Tone { MESSAGE, SUCCESS, FAIL }

    boolean online(UUID player);
    void notify(UUID player, String text, Tone tone);
    /** @return false, если в инвентаре нет места */
    boolean give(UUID player, String uid, Good good);
    /** Уникальные id товаров в инвентаре игрока. */
    List<String> carried(UUID player);
    boolean take(UUID player, String uid);
    boolean spawnTrader(UUID player, long dealId, String name);
    void removeTrader(long dealId);
    boolean nearTrader(UUID player, long dealId);
}
