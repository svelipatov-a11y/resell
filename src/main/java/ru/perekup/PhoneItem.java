package ru.perekup;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/** Телефон-предмет: ПКМ открывает то же приложение, что и клавиша V. */
public class PhoneItem extends Item {
    public PhoneItem(Settings settings) { super(settings); }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        if (user instanceof ServerPlayerEntity player) PerekupMod.sync(player, true, -1);
        return TypedActionResult.success(user.getStackInHand(hand), world.isClient());
    }
}
