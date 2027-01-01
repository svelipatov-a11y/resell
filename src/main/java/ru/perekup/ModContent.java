package ru.perekup;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/** Регистрация предметов и NPC. */
public final class ModContent {
    public static final Item GOODS = item("goods", new Item(new Item.Settings().maxCount(1)));
    public static final Item PHONE = item("phone", new PhoneItem(new Item.Settings().maxCount(1)));
    public static final EntityType<TraderEntity> TRADER = Registry.register(Registries.ENTITY_TYPE, id("trader"),
            EntityType.Builder.create(TraderEntity::new, SpawnGroup.MISC).dimensions(0.6f, 1.95f).build("trader"));

    private ModContent() {}

    public static Identifier id(String path) { return Identifier.of(PerekupMod.ID, path); }

    private static Item item(String name, Item item) { return Registry.register(Registries.ITEM, id(name), item); }

    static void init() {
        FabricDefaultAttributeRegistry.register(TRADER,
                MobEntity.createMobAttributes().add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> entries.add(PHONE));
    }
}
