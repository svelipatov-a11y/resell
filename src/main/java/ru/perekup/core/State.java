package ru.perekup.core;

import java.util.*;

/** Всё, что сохраняется в <мир>/perekup_data.json. */
public class State {
    public enum Flaw { NONE, DEFECT, FAKE }
    public enum Status { ACTIVE, SOLD, REMOVED }
    public enum Stage { TALK, AGREED, MEETING }

    public static class Player {
        public String name = "?";
        public long balance, earned, profit, sideJobAt;
        public int deals, scamsCaught, scammed, reputation = 50, unread;
        public String meetWorld; // личное место встреч
        public int meetX, meetY, meetZ;
        public List<String> parcels = new ArrayList<>(); // вещи, ждущие выдачи
    }
    public static class Item { public String good; public Flaw flaw = Flaw.NONE; public boolean known; public long paid; }
    public static class Listing {
        public long id, price, nextBuyerAt;
        public UUID owner;
        public String uid, good;
        public Status status = Status.ACTIVE;
    }
    public static class Deal {
        public long id, listing, offer, budget, deadline;
        public UUID seller;
        public String buyer;
        public Personality personality;
        public ScamType scam = ScamType.NONE;
        public Stage stage = Stage.TALK;
        public int patience;
        public boolean inspected;
        public List<String> log = new ArrayList<>();
    }
    public static class Lot {
        public long id, price, expires;
        public String good, seller, note;
        public Flaw flaw = Flaw.NONE;
        public Set<UUID> checked = new HashSet<>();
    }
    public static class Offer { public long id, price; public String good; public int stock; public boolean sale; }
    public static class Auction { public long id, bid, limit, ends, rivalAt; public String good; public UUID leader; }

    public long clock, nextId = 1, marketAt, lotAt, auctionAt, trendAt, rareAt;
    public Map<UUID, Player> players = new HashMap<>();
    public Map<String, Item> items = new HashMap<>();
    public List<Listing> listings = new ArrayList<>();
    public List<Deal> deals = new ArrayList<>();
    public List<Lot> lots = new ArrayList<>();
    public List<Offer> market = new ArrayList<>();
    public Auction auction;
    public Map<Category, Double> trends = new EnumMap<>(Category.class);
}
