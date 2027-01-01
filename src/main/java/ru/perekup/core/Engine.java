package ru.perekup.core;

import java.util.*;
import ru.perekup.core.State.*;

/** Ядро: общие вычисления, тик мира и разбор действий из телефона. Работает только на сервере. */
public class Engine {
    public Config cfg;
    public final State state;
    final Port port;
    final Random rnd;
    public final Market market;
    public final Sales sales;

    public Engine(Config cfg, State state, Port port, Random rnd) {
        this.cfg = cfg; this.state = state; this.port = port; this.rnd = rnd;
        this.market = new Market(this);
        this.sales = new Sales(this);
        // встречи не переживают перезапуск: NPC не сохраняются
        state.deals.forEach(d -> { if (d.stage == Stage.MEETING) d.stage = Stage.AGREED; });
    }

    public Player player(UUID id) {
        return state.players.computeIfAbsent(id, k -> {
            Player p = new Player();
            p.balance = cfg.startBalance;
            return p;
        });
    }

    public int level(Player p) {
        int level = 0;
        for (int i = 0; i < cfg.levelDeals.length; i++) if (p.deals >= cfg.levelDeals[i]) level = i;
        return level;
    }

    double trend(Category c) { return state.trends.getOrDefault(c, 1.0); }

    /** Рыночная стоимость исправной вещи прямо сейчас. */
    long worth(Good g) { return Math.max(1, Math.round(g.price * trend(g.category))); }

    double range(double a, double b) { return a + rnd.nextDouble() * (b - a); }

    static long round(double v) { return Math.max(10, Math.round(v / 10.0) * 10); }

    Flaw rollFlaw() {
        double r = rnd.nextDouble();
        return r < cfg.fakeChance ? Flaw.FAKE : r < cfg.fakeChance + cfg.defectChance ? Flaw.DEFECT : Flaw.NONE;
    }

    /** Случайный товар с учётом редкости; maxTier ограничивает категории. */
    Good randomGood(int maxTier) {
        List<Good> pool = cfg.goods.stream().filter(g -> g.category.tier <= maxTier).toList();
        int total = pool.stream().mapToInt(g -> g.rarity.weight).sum();
        int roll = rnd.nextInt(Math.max(1, total));
        for (Good g : pool) if ((roll -= g.rarity.weight) < 0) return g;
        return cfg.goods.get(0);
    }

    /** Уровень самого прокачанного игрока онлайн: от него зависит ассортимент. */
    int serverTier() {
        return state.players.entrySet().stream().filter(e -> port.online(e.getKey()))
                .mapToInt(e -> level(e.getValue())).max().orElse(0);
    }

    /** Создаёт вещь и отдаёт игроку (или кладёт в посылки). */
    Item deliver(UUID to, Good g, Flaw flaw, long paid) {
        String uid = UUID.randomUUID().toString();
        Item item = new Item();
        item.good = g.id; item.flaw = flaw; item.paid = paid;
        state.items.put(uid, item);
        hand(to, uid);
        return item;
    }

    void hand(UUID to, String uid) {
        Item item = state.items.get(uid);
        if (item == null) return;
        Good g = cfg.good(item.good);
        if (g == null) return;
        if (!port.online(to) || !port.give(to, uid, g)) player(to).parcels.add(uid);
    }

    void broadcast(String text) {
        state.players.keySet().stream().filter(port::online)
                .forEach(id -> port.notify(id, text, Port.Tone.MESSAGE));
    }

    /** Вызывается раз в секунду. */
    public void tick() {
        state.clock++;
        if (state.players.keySet().stream().noneMatch(port::online)) return;
        if (state.clock >= state.trendAt) {
            state.trendAt = state.clock + cfg.trendInterval;
            Category c = Category.values()[rnd.nextInt(Category.values().length)];
            double next = Math.max(0.8, Math.min(1.25, trend(c) + range(-0.15, 0.15)));
            if (Math.abs(next - trend(c)) > 0.07)
                broadcast("📈 " + c.title + (next > trend(c) ? " дорожает!" : " дешевеет!"));
            state.trends.put(c, next);
        }
        market.tick();
        sales.tick();
    }

    /** Единая точка входа для кнопок телефона. Все проверки — здесь, клиенту не доверяем. */
    public void handle(UUID who, String action, long id, long value) {
        Player p = player(who);
        value = Math.max(0, Math.min(value, 10_000_000));
        switch (action) {
            case "buy_market" -> market.buyOffer(who, id);
            case "buy_lot" -> market.buyLot(who, id);
            case "check_lot" -> market.checkLot(who, id);
            case "bid" -> market.bid(who, id);
            case "list" -> sales.list(who, id, value);
            case "cancel" -> sales.cancel(who, id);
            case "buy_player" -> sales.buyFromPlayer(who, id);
            case "accept" -> sales.accept(who, id);
            case "counter" -> sales.counter(who, id, value);
            case "reject" -> sales.reject(who, id);
            case "report" -> sales.report(who, id);
            case "link" -> sales.openLink(who, id);
            case "meet" -> sales.meet(who, id);
            case "inspect" -> sales.inspect(who, id);
            case "handover" -> sales.handover(who, id);
            case "read" -> p.unread = 0;
            case "parcels" -> {
                List<String> waiting = new ArrayList<>(p.parcels);
                p.parcels.clear();
                waiting.forEach(uid -> hand(who, uid));
            }
            case "job" -> {
                if (p.balance < 1500 && state.clock >= p.sideJobAt) {
                    p.balance += cfg.sideJobPay;
                    p.sideJobAt = state.clock + cfg.sideJobCooldown;
                }
            }
            default -> { }
        }
    }

    boolean pay(UUID who, long amount) {
        Player p = player(who);
        if (p.balance < amount) {
            port.notify(who, "Не хватает денег: нужно " + amount + " ₽", Port.Tone.FAIL);
            return false;
        }
        p.balance -= amount;
        return true;
    }
}
