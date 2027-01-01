package ru.perekup;

import java.util.*;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import ru.perekup.core.Good;
import ru.perekup.core.Port;
import ru.perekup.core.State;

/** Связь ядра с Minecraft: инвентарь, звуки, NPC. */
final class McPort implements Port {
    private final MinecraftServer server;
    private final Map<Long, TraderEntity> traders = new HashMap<>();
    State state;

    McPort(MinecraftServer server) { this.server = server; }

    private ServerPlayerEntity player(UUID id) { return server.getPlayerManager().getPlayer(id); }

    @Override public boolean online(UUID id) { return player(id) != null; }

    @Override
    public void notify(UUID id, String text, Tone tone) {
        ServerPlayerEntity p = player(id);
        if (p == null) return;
        p.sendMessage(Text.literal("[Перекуп] " + text), false);
        var sound = switch (tone) {
            case MESSAGE -> SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
            case SUCCESS -> SoundEvents.ENTITY_PLAYER_LEVELUP;
            case FAIL -> SoundEvents.ENTITY_VILLAGER_NO;
        };
        p.playSoundToPlayer(sound, SoundCategory.PLAYERS, 0.6f, 1.0f);
    }

    private static String uid(ItemStack stack) {
        if (!stack.isOf(ModContent.GOODS)) return "";
        return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt().getString("uid");
    }

    @Override
    public boolean give(UUID id, String uid, Good good) {
        ServerPlayerEntity p = player(id);
        if (p == null || p.getInventory().getEmptySlot() < 0) return false;
        ItemStack stack = new ItemStack(ModContent.GOODS);
        stack.set(DataComponentTypes.CUSTOM_NAME, Text.literal(good.name).styled(s -> s.withItalic(false)));
        stack.set(DataComponentTypes.CUSTOM_MODEL_DATA, new CustomModelDataComponent(good.model));
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, stack, nbt -> nbt.putString("uid", uid));
        return p.getInventory().insertStack(stack);
    }

    @Override
    public List<String> carried(UUID id) {
        ServerPlayerEntity p = player(id);
        if (p == null) return List.of();
        Set<String> found = new LinkedHashSet<>();
        for (int i = 0; i < p.getInventory().size(); i++) {
            String uid = uid(p.getInventory().getStack(i));
            if (!uid.isEmpty()) found.add(uid);
        }
        return new ArrayList<>(found);
    }

    @Override
    public boolean take(UUID id, String uid) {
        ServerPlayerEntity p = player(id);
        if (p == null) return false;
        for (int i = 0; i < p.getInventory().size(); i++) {
            if (uid(p.getInventory().getStack(i)).equals(uid)) {
                p.getInventory().removeStack(i);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean spawnTrader(UUID id, long dealId, String name) {
        ServerPlayerEntity p = player(id);
        if (p == null) return false;
        removeTrader(dealId);
        ServerWorld world = p.getServerWorld();
        State.Player data = state.players.get(id);

        BlockPos pos = null;
        boolean follow = true;
        // личная точка встреч: только в том же измерении и не дальше 128 блоков
        if (data != null && world.getRegistryKey().getValue().toString().equals(data.meetWorld)) {
            BlockPos point = new BlockPos(data.meetX, data.meetY, data.meetZ);
            if (point.isWithinDistance(p.getBlockPos(), 128)) {
                pos = point;
                follow = false;
            }
        }
        if (pos == null) pos = findSpot(world, p.getBlockPos());

        TraderEntity trader = ModContent.TRADER.create(world);
        if (trader == null) return false;
        trader.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        trader.setup(id, dealId, follow);
        trader.setCustomName(Text.literal(name));
        trader.setCustomNameVisible(true);
        if (!world.spawnEntity(trader)) return false;
        traders.put(dealId, trader);
        return true;
    }

    /** Ищет свободное место в 4–7 блоках; если не нашли, ставим рядом с игроком. */
    private static BlockPos findSpot(ServerWorld world, BlockPos center) {
        for (int attempt = 0; attempt < 24; attempt++) {
            double angle = world.getRandom().nextDouble() * Math.PI * 2;
            int dist = 4 + world.getRandom().nextInt(4);
            BlockPos base = center.add((int) (Math.cos(angle) * dist), 0, (int) (Math.sin(angle) * dist));
            for (int dy = 2; dy >= -3; dy--) {
                BlockPos at = base.up(dy);
                if (world.getBlockState(at).isAir() && world.getBlockState(at.up()).isAir()
                        && world.getBlockState(at.down()).isSolidBlock(world, at.down())) return at;
            }
        }
        return center;
    }

    @Override
    public void removeTrader(long dealId) {
        TraderEntity t = traders.remove(dealId);
        if (t != null) t.discard();
    }

    @Override
    public boolean nearTrader(UUID id, long dealId) {
        ServerPlayerEntity p = player(id);
        TraderEntity t = traders.get(dealId);
        return p != null && t != null && !t.isRemoved() && t.getWorld() == p.getWorld() && p.squaredDistanceTo(t) <= 36;
    }
}
