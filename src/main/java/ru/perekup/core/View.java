package ru.perekup.core;

import java.util.*;
import ru.perekup.core.State.*;

/** Модель экрана. Сервер собирает карточки, клиент только рисует: так клиент не знает секретов. */
public class View {
    public static class Button {
        public String label, action;
        public long id;
        public boolean input; // брать цену из поля ввода
        Button(String label, String action, long id, boolean input) {
            this.label = label; this.action = action; this.id = id; this.input = input;
        }
    }
    public static class Card {
        public String title = "", price = "", badge = "";
        public int icon; // custom_model_data, 0 = без картинки
        public List<String> lines = new ArrayList<>();
        public List<Button> buttons = new ArrayList<>();
        Card line(String s) { lines.add(s); return this; }
        Card button(String label, String action, long id) { buttons.add(new Button(label, action, id, false)); return this; }
        Card priced(String label, String action, long id) { buttons.add(new Button(label, action, id, true)); return this; }
    }

    public long balance;
    public int unread;
    public boolean open;
    public int tab = -1; // на какую вкладку переключиться
    public List<List<Card>> tabs = new ArrayList<>(); // Лента, Рынок, Мои, Чаты, Профиль

    private static Card card(List<Card> to, String title, String price, int icon) {
        Card c = new Card();
        c.title = title; c.price = price; c.icon = icon;
        to.add(c);
        return c;
    }

    public static View build(Engine e, UUID who) {
        View v = new View();
        State s = e.state;
        Player p = e.player(who);
        int level = e.level(p);
        v.balance = p.balance;
        v.unread = p.unread;
        for (int i = 0; i < 5; i++) v.tabs.add(new ArrayList<>());
        List<Card> feed = v.tabs.get(0), shop = v.tabs.get(1), mine = v.tabs.get(2), chats = v.tabs.get(3), me = v.tabs.get(4);

        int shown = 0;
        for (Listing l : s.listings) {
            Good g = e.cfg.good(l.good);
            if (g == null || l.status != Status.ACTIVE || l.owner.equals(who) || shown++ >= 30) continue;
            Card c = card(feed, g.name, l.price + " ₽", g.model).line("Продавец: " + e.player(l.owner).name);
            c.badge = "ИГРОК";
            c.button("Купить", "buy_player", l.id);
        }
        for (Lot l : s.lots) {
            Good g = e.cfg.good(l.good);
            if (g == null) continue;
            Card c = card(feed, g.name, l.price + " ₽", g.model)
                    .line(l.seller + " · " + g.rarity.title + " · " + (l.expires - s.clock) / 60 + " мин")
                    .line(l.note);
            if (level >= 3) c.line("Аналитика: рыночная ≈ " + e.worth(g) + " ₽");
            if (g.category.tier > level) c.line("🔒 Нужен уровень " + g.category.tier);
            else c.button("Купить", "buy_lot", l.id);
            if (l.checked.contains(who)) c.badge = l.flaw == Flaw.NONE ? "ПРОВЕРЕНО" : l.flaw == Flaw.FAKE ? "ПОДДЕЛКА" : "БРАК";
            else c.button("Проверить " + e.market.checkFee(who, l) + " ₽", "check_lot", l.id);
        }

        Auction a = s.auction;
        if (a != null && e.cfg.good(a.good) != null) {
            Good g = e.cfg.good(a.good);
            Card c = card(shop, "Аукцион: " + g.name, a.bid + " ₽", g.model)
                    .line("До конца: " + Math.max(0, a.ends - s.clock) + " с")
                    .line(who.equals(a.leader) ? "Вы лидируете" : "Ставка перебивается на 10%");
            c.badge = "ТОРГИ";
            if (!who.equals(a.leader)) c.button("Ставка " + e.market.nextBid(a) + " ₽", "bid", a.id);
        }
        for (Offer o : s.market) {
            Good g = e.cfg.good(o.good);
            if (g == null || o.stock <= 0) continue;
            Card c = card(shop, g.name, o.price + " ₽", g.model).line(g.category.title + " · осталось " + o.stock);
            if (o.sale) c.badge = "СКИДКА";
            if (g.category.tier > level) c.line("🔒 Нужен уровень " + g.category.tier);
            else c.button("Купить", "buy_market", o.id);
        }

        for (String uid : e.port.carried(who)) {
            Item item = s.items.get(uid);
            Good g = item == null ? null : e.cfg.good(item.good);
            if (g == null) continue;
            Card c = card(mine, g.name, "куплено за " + item.paid + " ₽", g.model).line("В инвентаре. Впишите цену внизу.");
            if (item.known && item.flaw != Flaw.NONE) c.badge = item.flaw == Flaw.FAKE ? "ПОДДЕЛКА" : "БРАК";
            c.priced("Выставить", "list", Sales.hash(uid));
        }
        for (int i = s.listings.size() - 1; i >= 0; i--) {
            Listing l = s.listings.get(i);
            Good g = e.cfg.good(l.good);
            if (g == null || !l.owner.equals(who)) continue;
            Card c = card(mine, g.name, l.price + " ₽", g.model);
            c.badge = l.status == Status.ACTIVE ? "АКТИВНО" : l.status == Status.SOLD ? "ПРОДАНО" : "СНЯТО";
            if (l.status == Status.ACTIVE) c.button("Снять", "cancel", l.id);
        }

        for (Deal d : s.deals) {
            if (!d.seller.equals(who)) continue;
            Listing l = e.sales.listing(d.listing);
            Good g = l == null ? null : e.cfg.good(l.good);
            if (g == null) continue;
            Card c = card(chats, d.buyer + " · " + g.name, d.offer + " ₽", g.model);
            c.line("Ваша цена: " + l.price + " ₽");
            c.lines.addAll(d.log);
            if (d.stage == Stage.TALK) {
                c.button("Принять", "accept", d.id).priced("Своя цена", "counter", d.id);
            } else if (d.stage == Stage.AGREED) {
                c.button("Встретиться", "meet", d.id);
            } else {
                c.badge = "ВСТРЕЧА";
                c.button("Передать товар", "handover", d.id);
                if (!d.inspected) c.button("Проверить оплату", "inspect", d.id);
                c.button("Позвать снова", "meet", d.id);
            }
            if (d.scam == ScamType.PHISHING) c.button("Открыть ссылку", "link", d.id);
            c.button("Отказать", "reject", d.id).button("Пожаловаться", "report", d.id);
        }

        Card profile = card(me, p.name, p.balance + " ₽", 0)
                .line(String.format(Locale.ROOT, "Рейтинг %.1f ★ · репутация %d/100", 1 + p.reputation / 25.0, p.reputation))
                .line("Уровень " + level + " · мест для объявлений: " + e.sales.slots(p))
                .line("Продаж: " + p.deals + " · выручка: " + p.earned + " ₽")
                .line("Прибыль: " + p.profit + " ₽")
                .line("Мошенников поймано: " + p.scamsCaught + " · обманут: " + p.scammed);
        if (level + 1 < e.cfg.levelDeals.length)
            profile.line("До уровня " + (level + 1) + ": ещё " + (e.cfg.levelDeals[level + 1] - p.deals) + " продаж");
        if (!p.parcels.isEmpty()) card(me, "Посылки: " + p.parcels.size(), "", 0).button("Забрать", "parcels", 0);
        if (p.balance < 1500) {
            Card job = card(me, "Подработка грузчиком", "+" + e.cfg.sideJobPay + " ₽", 0);
            if (s.clock >= p.sideJobAt) job.button("Выйти на смену", "job", 0);
            else job.line("Снова через " + (p.sideJobAt - s.clock) + " с");
        }
        for (Category cat : Category.values())
            card(me, "Спрос: " + cat.title, Math.round(e.trend(cat) * 100) + "%", 0);
        return v;
    }
}
