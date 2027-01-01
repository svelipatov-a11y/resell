package ru.perekup;

import com.google.gson.Gson;
import com.mojang.brigadier.arguments.LongArgumentType;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.WorldSavePath;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.perekup.core.*;

public class PerekupMod implements ModInitializer {
    public static final String ID = "perekup";
    private static final Logger LOG = LoggerFactory.getLogger(ID);
    private static final Gson GSON = new Gson();

    private static Engine engine;
    private static McPort port;
    private static Path dataFile;
    private static int ticks;
    private static final Map<UUID, Integer> clicks = new HashMap<>(); // защита от спама пакетами

    private static Path configFile() { return FabricLoader.getInstance().getConfigDir().resolve("perekup.json"); }

    @Override
    public void onInitialize() {
        ModContent.init();
        Net.register();

        ServerLifecycleEvents.SERVER_STARTED.register(PerekupMod::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> save());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { engine = null; port = null; });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (engine == null || ++ticks % 20 != 0) return;
            clicks.clear();
            engine.tick();
            if (ticks % 100 == 0) save();
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (engine == null) return;
            State.Player p = engine.player(handler.player.getUuid());
            p.name = handler.player.getGameProfile().getName();
            if (!p.parcels.isEmpty()) port.notify(handler.player.getUuid(), "Вас ждут посылки: вкладка «Профиль»", Port.Tone.MESSAGE);
        });

        ServerPlayNetworking.registerGlobalReceiver(Net.ActionC2S.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            if (engine == null || clicks.merge(player.getUuid(), 1, Integer::sum) > 15) return;
            if (!payload.action().equals("sync")) {
                engine.handle(player.getUuid(), payload.action(), payload.id(), payload.value());
            }
            sync(player, false, -1);
        });

        // ударить покупателя — плохая идея
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!(entity instanceof TraderEntity trader)) return ActionResult.PASS;
            if (!world.isClient() && engine != null && player.getUuid().equals(trader.owner())) {
                engine.sales.punched(player.getUuid(), trader.dealId());
            }
            return ActionResult.FAIL;
        });

        registerCommands();
    }

    private static void start(MinecraftServer server) {
        try {
            Config cfg = Config.load(configFile());
            dataFile = server.getSavePath(WorldSavePath.ROOT).resolve("perekup_data.json");
            State state = Storage.load(dataFile);
            port = new McPort(server);
            port.state = state;
            engine = new Engine(cfg, state, port, new Random());
        } catch (IOException e) {
            // не продолжаем, чтобы не затереть чужие деньги пустым состоянием
            throw new UncheckedIOException("Perekup: не удалось прочитать конфиг или сохранение", e);
        }
    }

    private static void save() {
        if (engine == null) return;
        try {
            Storage.save(dataFile, engine.state);
        } catch (IOException e) {
            LOG.error("Не удалось сохранить {}", dataFile, e);
        }
    }

    /** Отправить игроку свежий экран телефона. */
    static void sync(ServerPlayerEntity player, boolean open, int tab) {
        if (engine == null) return;
        engine.player(player.getUuid()).name = player.getGameProfile().getName();
        View view = View.build(engine, player.getUuid());
        view.open = open;
        view.tab = tab;
        String json = GSON.toJson(view);
        if (json.length() > Net.MAX_JSON) {
            LOG.warn("Экран слишком большой ({} символов), уменьшите maxLots/marketSize", json.length());
            return;
        }
        ServerPlayNetworking.send(player, new Net.StateS2C(json));
    }

    private static void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(
                CommandManager.literal("perekup")
                        .then(CommandManager.literal("meetpoint")
                                .then(CommandManager.literal("set").executes(c -> meetpoint(c.getSource(), true)))
                                .then(CommandManager.literal("clear").executes(c -> meetpoint(c.getSource(), false))))
                        .then(CommandManager.literal("money").requires(s -> s.hasPermissionLevel(2))
                                .then(CommandManager.argument("player", EntityArgumentType.player())
                                        .then(CommandManager.argument("amount", LongArgumentType.longArg(0, 1_000_000_000))
                                                .executes(c -> {
                                                    ServerPlayerEntity p = EntityArgumentType.getPlayer(c, "player");
                                                    engine.player(p.getUuid()).balance = LongArgumentType.getLong(c, "amount");
                                                    c.getSource().sendFeedback(() -> Text.literal("Баланс изменён"), true);
                                                    return 1;
                                                }))))
                        .then(CommandManager.literal("reload").requires(s -> s.hasPermissionLevel(2)).executes(c -> {
                            try {
                                engine.cfg = Config.load(configFile());
                                c.getSource().sendFeedback(() -> Text.literal("Конфиг перечитан"), true);
                                return 1;
                            } catch (IOException | RuntimeException e) {
                                c.getSource().sendError(Text.literal("Ошибка в конфиге: " + e.getMessage()));
                                return 0;
                            }
                        }))));
    }

    private static int meetpoint(ServerCommandSource source, boolean set)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayerEntity p = source.getPlayerOrThrow();
        State.Player data = engine.player(p.getUuid());
        data.meetWorld = set ? p.getServerWorld().getRegistryKey().getValue().toString() : null;
        data.meetX = p.getBlockX();
        data.meetY = p.getBlockY();
        data.meetZ = p.getBlockZ();
        source.sendFeedback(() -> Text.literal(set ? "Место встреч сохранено" : "Место встреч сброшено"), false);
        return 1;
    }
}
