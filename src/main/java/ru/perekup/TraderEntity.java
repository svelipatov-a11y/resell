package ru.perekup;

import java.util.UUID;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

/** Покупатель, пришедший на встречу. Не сохраняется в мире: после перезапуска его зовут заново. */
public class TraderEntity extends PathAwareEntity {
    private UUID owner;
    private long dealId;
    private boolean follow;

    public TraderEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        setInvulnerable(true);
    }

    void setup(UUID owner, long dealId, boolean follow) {
        this.owner = owner;
        this.dealId = dealId;
        this.follow = follow;
    }

    public UUID owner() { return owner; }
    public long dealId() { return dealId; }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(5, new LookAtEntityGoal(this, PlayerEntity.class, 10f));
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient() || age % 10 != 0) return;
        PlayerEntity player = owner == null ? null : getWorld().getPlayerByUuid(owner);
        if (player == null) {
            discard();
        } else if (follow && squaredDistanceTo(player) > 9) {
            getNavigation().startMovingTo(player, 1.0);
        } else {
            getNavigation().stop();
        }
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (player instanceof ServerPlayerEntity p && p.getUuid().equals(owner)) PerekupMod.sync(p, true, 3);
        return ActionResult.success(getWorld().isClient());
    }

    @Override
    public boolean shouldSave() { return false; }
}
