package ru.perekup.core;

import java.util.UUID;
import ru.perekup.core.State.*;

/** Закупка: рынок с фиксированными ценами, лоты NPC в ленте и аукцион. Всё общее для сервера. */
public class Market {
    private static final String[] SELLERS = {"Дядя Стив", "Алекс_93", "Баба Зина", "Гарик", "Марина К.", "Эндер-Олег", "Кузьмич"};
    private static final String[] CALM = {"Продаю за ненадобностью.", "Пользовался аккуратно.", "Есть чек и коробка.", "Торг у подъезда."};
    private static final String[] SHADY = {"Только предоплата, срочно!", "Аккаунт создан вчера.", "Фото из интернета.", "Отдаю дёшево, уезжаю."};
    private final Engine e;

    Market(Engine e) { this.e = e; }

    void tick() {
        State s = e.state;
        if (s.clock >= s.marketAt || s.market.isEmpty()) refresh();
        s.lots.removeIf(l -> l.expires <= s.clock);
        if (s.clock >= s.lotAt && s.lots.size() < e.cfg.maxLots) {
            s.lotAt = s.clock + e.cfg.lotInterval;
            addLot(e.randomGood(e.serverTier()), e.range(0.7, 1.15), e.cfg.lotLifetime);
        }
        if (s.rareAt == 0) s.rareAt = s.clock + e.cfg.rareLotInterval;
        if (s.clock >= s.rareAt) {
            s.rareAt = s.clock + e.cfg.rareLotInterval;
            Good g = e.randomGood(Category.COLLECTIBLES.tier);
            addLot(g, 0.65, 180);
            e.broadcast("🔥 Редкий лот в ленте: " + g.name + " — на 3 минуты!");
        }
        tickAuction();
    }

    private void refresh() {
        State s = e.state;
        s.marketAt = s.clock + e.cfg.marketRefresh;
        s.market.clear();
        boolean season = e.rnd.nextDouble() < 0.15;
        Category saleCat = Category.values()[e.rnd.nextInt(Category.values().length)];
        for (int i = 0; i < e.cfg.marketSize; i++) {
            Good g = e.randomGood(e.serverTier());
            Offer o = new Offer();
            o.id = s.nextId++;
            o.good = g.id;
            o.sale = (season && g.category == saleCat) || e.rnd.nextDouble() < e.cfg.discountChance;
            double price = e.worth(g) * e.range(0.98, 1.15) * (o.sale ? e.cfg.discountFactor : 1);
            o.price = Engine.round(Math.max(g.minBuy, price));
            o.stock = 1 + e.rnd.nextInt(2);
            s.market.add(o);
        }
    }

    private void addLot(Good g, double factor, int life) {
        Lot l = new Lot();
        l.id = e.state.nextId++;
        l.good = g.id;
        l.flaw = e.rollFlaw();
        if (l.flaw == Flaw.FAKE) factor *= 0.8; // подделки подозрительно дешёвые
        l.price = Engine.round(Math.max(g.minBuy, e.worth(g) * factor));
        l.seller = SELLERS[e.rnd.nextInt(SELLERS.length)];
        // подсказка не гарантирует правду: бывают и честные «подозрительные» продавцы
        boolean shady = e.rnd.nextDouble() < (l.flaw == Flaw.NONE ? 0.12 : 0.7);
        String[] pool = shady ? SHADY : CALM;
        l.note = pool[e.rnd.nextInt(pool.length)];
        l.expires = e.state.clock + life;
        e.state.lots.add(l);
    }

    private boolean locked(UUID who, Good g) {
        if (g.category.tier <= e.level(e.player(who))) return false;
        e.port.notify(who, "Категория «" + g.category.title + "» откроется на уровне " + g.category.tier, Port.Tone.FAIL);
        return true;
    }

    void buyOffer(UUID who, long id) {
        Offer o = e.state.market.stream().filter(x -> x.id == id && x.stock > 0).findFirst().orElse(null);
        if (o == null) return;
        Good g = e.cfg.good(o.good);
        if (g == null || locked(who, g) || !e.pay(who, o.price)) return;
        o.stock--;
        e.deliver(who, g, Flaw.NONE, o.price); // на рынке всё проверено
        e.port.notify(who, "Куплено: " + g.name, Port.Tone.SUCCESS);
    }

    long checkFee(UUID who, Lot l) {
        double fee = l.price * e.cfg.checkFee * (e.level(e.player(who)) >= 2 ? 0.5 : 1);
        return Engine.round(fee);
    }

    private Lot lot(long id) {
        return e.state.lots.stream().filter(x -> x.id == id).findFirst().orElse(null);
    }

    void checkLot(UUID who, long id) {
        Lot l = lot(id);
        if (l == null || l.checked.contains(who) || !e.pay(who, checkFee(who, l))) return;
        l.checked.add(who);
    }

    void buyLot(UUID who, long id) {
        Lot l = lot(id);
        if (l == null) return;
        Good g = e.cfg.good(l.good);
        if (g == null || locked(who, g) || !e.pay(who, l.price)) return;
        e.state.lots.remove(l);
        Item item = e.deliver(who, g, l.flaw, l.price);
        item.known = l.checked.contains(who); // проверенный дефект игроку уже известен
        e.port.notify(who, "Сделка с продавцом " + l.seller + ": " + g.name, Port.Tone.SUCCESS);
    }

    private void tickAuction() {
        State s = e.state;
        if (s.auctionAt == 0) s.auctionAt = s.clock + 120;
        Auction a = s.auction;
        if (a == null) {
            if (s.clock < s.auctionAt) return;
            Good g = e.randomGood(e.serverTier());
            a = new Auction();
            a.id = s.nextId++;
            a.good = g.id;
            a.bid = Engine.round(e.worth(g) * 0.5);
            a.limit = Engine.round(e.worth(g) * e.range(0.65, 1.1));
            a.ends = s.clock + e.cfg.auctionDuration;
            s.auction = a;
            e.broadcast("🔨 Аукцион: " + g.name + " от " + a.bid + " ₽");
            return;
        }
        // NPC-соперник перебивает ставку, пока не упрётся в свой лимит
        if (a.leader != null && a.rivalAt > 0 && s.clock >= a.rivalAt && nextBid(a) <= a.limit) {
            e.player(a.leader).balance += a.bid;
            e.port.notify(a.leader, "Вашу ставку перебили!", Port.Tone.MESSAGE);
            a.bid = nextBid(a);
            a.leader = null;
            a.rivalAt = 0;
        }
        if (s.clock >= a.ends) {
            Good g = e.cfg.good(a.good);
            if (a.leader != null && g != null) {
                e.deliver(a.leader, g, Flaw.NONE, a.bid);
                e.port.notify(a.leader, "Вы выиграли аукцион: " + g.name, Port.Tone.SUCCESS);
            }
            s.auction = null;
            s.auctionAt = s.clock + e.cfg.auctionInterval;
        }
    }

    long nextBid(Auction a) { return Engine.round(a.bid * 1.1 + 10); }

    void bid(UUID who, long id) {
        Auction a = e.state.auction;
        if (a == null || a.id != id || who.equals(a.leader)) return;
        Good g = e.cfg.good(a.good);
        long amount = nextBid(a);
        if (g == null || locked(who, g) || !e.pay(who, amount)) return;
        if (a.leader != null) {
            e.player(a.leader).balance += a.bid; // возврат залога прежнему лидеру
            e.port.notify(a.leader, "Вашу ставку перебил другой игрок!", Port.Tone.MESSAGE);
        }
        a.leader = who;
        a.bid = amount;
        a.rivalAt = e.state.clock + 5 + e.rnd.nextInt(10);
        a.ends = Math.max(a.ends, e.state.clock + 20); // защита от снайпинга
    }
}
