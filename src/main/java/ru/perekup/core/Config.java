package ru.perekup.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** config/perekup.json. Все времена в секундах. Отсутствующие поля берутся по умолчанию. */
public class Config {
    public long startBalance = 10_000;
    public int marketRefresh = 600;
    public int marketSize = 7;
    public double discountChance = 0.25;
    public double discountFactor = 0.75;
    public int lotInterval = 45;
    public int maxLots = 8;
    public int lotLifetime = 600;
    public double defectChance = 0.12;
    public double fakeChance = 0.07;
    public double checkFee = 0.04;
    public int buyerDelayMin = 30;
    public int buyerDelayMax = 120;
    public double overpricePenalty = 3.0;  // чем больше, тем сильнее NPC игнорируют дорогие лоты
    public double scamChance = 0.18;
    public double changedMindChance = 0.05;
    public int meetingTimeout = 600;
    public int auctionInterval = 900;
    public int auctionDuration = 180;
    public int trendInterval = 420;
    public int rareLotInterval = 1500;
    public int[] levelDeals = {0, 5, 15, 30};
    public long sideJobPay = 800;
    public int sideJobCooldown = 600;
    public List<Good> goods = defaults();

    private static List<Good> defaults() {
        List<Good> g = new ArrayList<>();
        g.add(new Good(1, "sneakers", "Кроссовки «Крипер Макс»", Category.CLOTHES, Rarity.COMMON, 1200));
        g.add(new Good(2, "hoodie", "Худи с эндерменом", Category.CLOTHES, Rarity.COMMON, 800));
        g.add(new Good(3, "jacket", "Винтажная кожанка", Category.CLOTHES, Rarity.UNCOMMON, 2600));
        g.add(new Good(4, "chair", "Геймерское кресло", Category.FURNITURE, Rarity.COMMON, 3500));
        g.add(new Good(5, "sofa", "Диван «почти новый»", Category.FURNITURE, Rarity.UNCOMMON, 5200));
        g.add(new Good(6, "lamp", "Лампа из светокамня", Category.FURNITURE, Rarity.COMMON, 900));
        g.add(new Good(7, "phone", "Смартфон RedstonePhone", Category.ELECTRONICS, Rarity.UNCOMMON, 9000));
        g.add(new Good(8, "console", "Приставка BlockStation", Category.ELECTRONICS, Rarity.UNCOMMON, 14000));
        g.add(new Good(9, "laptop", "Ноутбук на кварце", Category.ELECTRONICS, Rarity.RARE, 22000));
        g.add(new Good(10, "gpu", "Видеокарта с майнинга", Category.ELECTRONICS, Rarity.RARE, 18000));
        g.add(new Good(11, "coin", "Монета древних", Category.COLLECTIBLES, Rarity.RARE, 30000));
        g.add(new Good(12, "vinyl", "Редкая пластинка", Category.COLLECTIBLES, Rarity.RARE, 16000));
        g.add(new Good(13, "dragon", "Фигурка дракона", Category.COLLECTIBLES, Rarity.EPIC, 55000));
        g.add(new Good(14, "card", "Коллекционная карточка", Category.COLLECTIBLES, Rarity.EPIC, 40000));
        return g;
    }

    public Good good(String id) {
        for (Good g : goods) if (g.id.equals(id)) return g;
        return null;
    }

    /** Читает конфиг; если файла нет, создаёт его. Битый файл не перезаписывается. */
    public static Config load(Path path) throws IOException {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        if (!Files.exists(path)) {
            Config c = new Config();
            Files.createDirectories(path.toAbsolutePath().getParent());
            Files.writeString(path, gson.toJson(c), StandardCharsets.UTF_8);
            return c;
        }
        Config c = gson.fromJson(Files.readString(path, StandardCharsets.UTF_8), Config.class);
        if (c == null || c.goods == null || c.goods.isEmpty()) throw new IOException("Пустой конфиг: " + path);
        c.buyerDelayMax = Math.max(c.buyerDelayMax, c.buyerDelayMin);
        return c;
    }
}
