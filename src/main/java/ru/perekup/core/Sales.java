package ru.perekup.core;

import java.util.*;
import ru.perekup.core.State.*;

/** Продажа: объявления, NPC-покупатели, торг, встречи и обман. Покупатели личные у каждого игрока. */
public class Sales {
    private static final String[] BUYERS = {"Виталик", "Ольга П.", "Рустам", "Профессор Блок", "Света", "Жора", "Тётя Люба", "Максон"};
    private static final String[] CALM = {"Профиль с отзывами, 4.8★", "На площадке 3 года", "Пишет вежливо и по делу"};
    private static final String[] ODD = {"Аккаунт без отзывов", "«Давайте быстрее»", "Странно построенные фразы"};
    private final Engine e;

    Sales(Engine e) { this.e = e; }

    public int slots(Player p) { return 3 + e.level(p) * 2; }

    Listing listing(long id) {
        return e.state.listings.stream().filter(l -> l.id == id).findFirst().orElse(null);
    }

    private Deal deal(UUID who, long id) {
        return e.state.deals.stream().filter(d -> d.id == id && d.seller.equals(who)).findFirst().orElse(null);
    }

    private long delay(Player p) {
        double base = e.range(e.cfg.buyerDelayMin, e.cfg.buyerDelayMax);
        return Math.round(base * (1.4 - p.reputation / 125.0)); // хорошая репутация — покупатели быстрее
    }

    private static void reputation(Player p, int delta) { p.reputation = Math.max(0, Math.min(100, p.reputation + delta)); }

    /** Выставить вещь. uidHash — короткий идентификатор вещи из инвентаря. Вещь уходит в залог. */
    void list(UUID who, long uidHash, long price) {
        Player p = e.player(who);
        String uid = e.port.carried(who).stream().filter(u -> hash(u) == uidHash).findFirst().orElse(null);
        if (uid == null || !e.state.items.containsKey(uid)) return;
        // защита от копий из креатива: одну вещь нельзя выставить дважды
        if (e.state.listings.stream().anyMatch(x -> x.status == Status.ACTIVE && x.uid.equals(uid))) return;
        if (price < 10) { e.port.notify(who, "Укажите цену от 10 ₽ в поле внизу", Port.Tone.FAIL); return; }
        long active = e.state.listings.stream().filter(l -> l.owner.equals(who) && l.status == Status.ACTIVE).count();
        if (active >= slots(p)) { e.port.notify(who, "Все места для объявлений заняты", Port.Tone.FAIL); return; }
        if (!e.port.take(who, uid)) return;
        Listing l = new Listing();
        l.id = e.state.nextId++;
        l.owner = who;
        l.uid = uid;
        l.good = e.state.items.get(uid).good;
        l.price = price;
        l.nextBuyerAt = e.state.clock + delay(p) / 2;
        e.state.listings.add(l);
    }

    public static long hash(String uid) { return UUID.fromString(uid).getMostSignificantBits() >>> 1; }

    void cancel(UUID who, long id) {
        Listing l = listing(id);
        if (l == null || !l.owner.equals(who) || l.status != Status.ACTIVE) return;
        close(l, Status.REMOVED);
        e.hand(who, l.uid);
    }

    /** Закрывает объявление и все переговоры по нему. */
    private void close(Listing l, Status status) {
        l.status = status;
        for (Deal d : new ArrayList<>(e.state.deals)) if (d.listing == l.id) drop(d);
        // история: не больше 10 закрытых объявлений на игрока
        List<Listing> old = e.state.listings.stream().filter(x -> x.owner.equals(l.owner) && x.status != Status.ACTIVE).toList();
        for (int i = 0; i < old.size() - 10; i++) e.state.listings.remove(old.get(i));
    }

    private void drop(Deal d) {
        e.port.removeTrader(d.id);
        e.state.deals.remove(d);
    }

    void buyFromPlayer(UUID who, long id) {
        Listing l = listing(id);
        if (l == null || l.status != Status.ACTIVE || l.owner.equals(who)) return;
        Item item = e.state.items.get(l.uid);
        Good g = e.cfg.good(l.good);
        if (item == null || g == null || !e.pay(who, l.price)) return;
        Player seller = e.player(l.owner);
        seller.balance += l.price;
        seller.earned += l.price;
        seller.profit += l.price - item.paid;
        item.paid = l.price;
        item.known = false;
        close(l, Status.SOLD);
        e.hand(who, l.uid);
        // сделки между игроками не идут в прогрессию, чтобы друзья не накручивали уровень
        e.port.notify(l.owner, e.player(who).name + " купил у вас: " + g.name, Port.Tone.SUCCESS);
    }

    void tick() {
        for (Listing l : new ArrayList<>(e.state.listings)) {
            if (l.status != Status.ACTIVE || !e.port.online(l.owner) || e.state.clock < l.nextBuyerAt) continue;
            Player p = e.player(l.owner);
            l.nextBuyerAt = e.state.clock + delay(p);
            Good g = e.cfg.good(l.good);
            if (g == null || e.state.deals.stream().filter(d -> d.listing == l.id).count() >= 2) continue;
            double ratio = (double) l.price / e.worth(g);
            double interest = ratio <= 1 ? 1 : Math.exp(-(ratio - 1) * e.cfg.overpricePenalty);
            boolean keen = e.rnd.nextDouble() < interest;
            if (keen || e.rnd.nextDouble() < 0.04) newBuyer(l, g, p);
        }
        for (Deal d : new ArrayList<>(e.state.deals)) {
            if (d.stage == Stage.MEETING && e.state.clock > d.deadline) {
                reputation(e.player(d.seller), -3);
                e.port.notify(d.seller, d.buyer + " не дождался и ушёл", Port.Tone.FAIL);
                drop(d);
            }
        }
    }

    private void newBuyer(Listing l, Good g, Player p) {
        Deal d = new Deal();
        d.id = e.state.nextId++;
        d.listing = l.id;
        d.seller = l.owner;
        d.buyer = BUYERS[e.rnd.nextInt(BUYERS.length)];
        d.personality = Personality.values()[e.rnd.nextInt(Personality.values().length)];
        double repFactor = 0.9 + p.reputation / 500.0;
        d.budget = Engine.round(Math.min(g.maxSell * e.trend(g.category),
                e.worth(g) * e.range(d.personality.min, d.personality.max) * repFactor));
        d.patience = d.personality.patience;
        boolean scam = e.rnd.nextDouble() < e.cfg.scamChance;
        if (scam) {
            d.scam = ScamType.values()[1 + e.rnd.nextInt(ScamType.values().length - 1)];
            // мошенник маскируется под обычного или щедрого и не торгуется
            d.personality = e.rnd.nextBoolean() ? Personality.NORMAL : Personality.GENEROUS;
            d.offer = l.price <= g.maxSell * 2L ? l.price : d.budget;
            d.stage = Stage.AGREED;
            d.log.add(d.buyer + ": Беру за " + d.offer + " ₽, не торгуясь!");
            d.log.add(d.buyer + ": " + d.scam.clues[e.rnd.nextInt(d.scam.clues.length)]);
        } else {
            boolean agrees = l.price <= d.budget && (d.personality != Personality.TOUGH || e.rnd.nextDouble() < 0.3);
            d.offer = agrees ? l.price : Engine.round(Math.min(l.price * 0.92, d.budget * e.range(0.8, 0.93)));
            if (agrees) d.stage = Stage.AGREED;
            d.log.add(d.buyer + ": " + (agrees ? "Цена устраивает, " + d.offer + " ₽. Когда встретимся?"
                    : d.personality.greeting.replace("{p}", d.offer + " ₽")));
        }
        // честные тоже иногда выглядят странно, поэтому одной подсказке верить нельзя
        String[] pool = e.rnd.nextDouble() < (scam ? 0.75 : 0.15) ? ODD : CALM;
        d.log.add("ⓘ " + pool[e.rnd.nextInt(pool.length)]);
        e.state.deals.add(d);
        p.unread++;
        e.port.notify(l.owner, "💬 " + d.buyer + " пишет про «" + g.name + "»", Port.Tone.MESSAGE);
    }

    private void say(Deal d, String line) {
        d.log.add(line);
        while (d.log.size() > 8) d.log.remove(0);
    }

    void accept(UUID who, long id) {
        Deal d = deal(who, id);
        if (d == null || d.stage != Stage.TALK) return;
        d.stage = Stage.AGREED;
        say(d, "Вы: Договорились, " + d.offer + " ₽.");
    }

    void counter(UUID who, long id, long price) {
        Deal d = deal(who, id);
        if (d == null || d.stage != Stage.TALK || price < 10) return;
        say(d, "Вы: Могу отдать за " + price + " ₽.");
        if (price <= Math.max(d.offer, d.budget)) {
            d.offer = price;
            d.stage = Stage.AGREED;
            say(d, d.buyer + ": Ладно, по рукам!");
            return;
        }
        d.patience -= price > d.budget * 1.4 ? 2 : 1; // наглая цена злит сильнее
        if (d.patience <= 0) {
            reputation(e.player(who), -1);
            e.port.notify(who, d.buyer + ": «Да ну вас!» — и ушёл", Port.Tone.FAIL);
            drop(d);
            return;
        }
        d.offer = Math.max(d.offer, Engine.round(d.offer + (d.budget - d.offer) * 0.5));
        say(d, d.buyer + ": Дорого. Максимум " + d.offer + " ₽.");
    }

    void reject(UUID who, long id) {
        Deal d = deal(who, id);
        if (d != null) drop(d);
    }

    void report(UUID who, long id) {
        Deal d = deal(who, id);
        if (d == null) return;
        Player p = e.player(who);
        if (d.scam != ScamType.NONE) {
            p.scamsCaught++;
            reputation(p, 4);
            e.port.notify(who, "Поддержка: это был мошенник. Спасибо за бдительность!", Port.Tone.SUCCESS);
        } else {
            reputation(p, -3);
            e.port.notify(who, "Поддержка: жалоба не подтвердилась. Репутация снижена", Port.Tone.FAIL);
        }
        drop(d);
    }

    /** Игрок ударил покупателя. */
    public void punched(UUID who, long id) {
        Deal d = deal(who, id);
        if (d == null) return;
        reputation(e.player(who), -8);
        e.port.notify(who, d.buyer + " в шоке и уходит. Репутация снижена", Port.Tone.FAIL);
        drop(d);
    }

    /** Фишинговая ссылка. Кнопка есть только у тех, кто её «прислал». */
    void openLink(UUID who, long id) {
        Deal d = deal(who, id);
        if (d == null || d.scam != ScamType.PHISHING) return;
        Player p = e.player(who);
        long lost = Math.min(p.balance, Math.max(500, d.offer / 2));
        p.balance -= lost;
        p.scammed++;
        e.port.notify(who, "Это был фишинг! Списано " + lost + " ₽", Port.Tone.FAIL);
        drop(d);
    }

    void meet(UUID who, long id) {
        Deal d = deal(who, id);
        if (d == null || d.stage == Stage.TALK || d.scam == ScamType.PHISHING) {
            if (d != null && d.scam == ScamType.PHISHING) say(d, d.buyer + ": Встречаться не могу, жмите на ссылку.");
            return;
        }
        // один NPC на игрока
        for (Deal other : e.state.deals) {
            if (other.seller.equals(who) && other.stage == Stage.MEETING) {
                e.port.removeTrader(other.id);
                other.stage = Stage.AGREED;
            }
        }
        if (!e.port.spawnTrader(who, d.id, d.buyer)) return;
        d.stage = Stage.MEETING;
        d.deadline = e.state.clock + e.cfg.meetingTimeout;
        e.port.notify(who, d.buyer + " идёт на встречу. Нажмите на него ПКМ", Port.Tone.MESSAGE);
    }

    private Deal atMeeting(UUID who, long id) {
        Deal d = deal(who, id);
        if (d == null || d.stage != Stage.MEETING) return null;
        if (e.port.nearTrader(who, d.id)) return d;
        e.port.notify(who, "Подойдите ближе к покупателю", Port.Tone.FAIL);
        return null;
    }

    void inspect(UUID who, long id) {
        Deal d = atMeeting(who, id);
        if (d == null || d.inspected) return;
        d.inspected = true;
        double accuracy = e.level(e.player(who)) >= 2 ? 0.95 : 0.8;
        boolean found = d.scam != ScamType.NONE && e.rnd.nextDouble() < accuracy;
        say(d, found ? "⚠ " + d.scam.proof : "✔ Явных проблем не видно.");
    }

    void handover(UUID who, long id) {
        Deal d = atMeeting(who, id);
        if (d == null) return;
        Listing l = listing(d.listing);
        Player p = e.player(who);
        Item item = l == null ? null : e.state.items.get(l.uid);
        Good g = l == null ? null : e.cfg.good(l.good);
        if (item == null || g == null || l.status != Status.ACTIVE) { drop(d); return; }

        if (d.scam != ScamType.NONE) {
            p.scammed++;
            reputation(p, -2);
            p.profit -= item.paid;
            close(l, Status.SOLD);
            e.state.items.remove(l.uid);
            if (d.scam == ScamType.SWAP) e.deliver(who, e.randomGood(e.level(p)), Flaw.FAKE, 0);
            e.port.notify(who, "Вас обманули! " + d.scam.proof, Port.Tone.FAIL);
            return;
        }
        if (e.rnd.nextDouble() < e.cfg.changedMindChance) {
            e.port.notify(who, d.buyer + " передумал покупать", Port.Tone.FAIL);
            drop(d);
            return;
        }
        if (item.flaw != Flaw.NONE && !item.known && e.rnd.nextDouble() < 0.5) {
            // покупатель заметил брак: сбивает цену и раскрывает дефект
            item.known = true;
            d.offer = Engine.round(d.offer * (item.flaw == Flaw.FAKE ? 0.2 : 0.5));
            d.budget = d.offer;
            say(d, d.buyer + ": Да это " + (item.flaw == Flaw.FAKE ? "подделка" : "брак") + "! Только за " + d.offer + " ₽.");
            return;
        }
        p.balance += d.offer;
        p.earned += d.offer;
        p.profit += d.offer - item.paid;
        int before = e.level(p);
        p.deals++;
        boolean cheated = item.flaw != Flaw.NONE && item.known && d.offer > e.worth(g) * 0.7;
        reputation(p, cheated ? -8 : 2);
        close(l, Status.SOLD);
        e.state.items.remove(l.uid);
        e.port.notify(who, "Продано за " + d.offer + " ₽" + (cheated ? ". Покупатель оставил злой отзыв" : ""), Port.Tone.SUCCESS);
        if (e.level(p) > before) e.port.notify(who, "🎉 Уровень " + e.level(p) + "! Новые товары и места", Port.Tone.SUCCESS);
    }
}
