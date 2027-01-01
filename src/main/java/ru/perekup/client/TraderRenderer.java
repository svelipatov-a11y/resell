package ru.perekup.client;

import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.util.Identifier;
import ru.perekup.ModContent;
import ru.perekup.TraderEntity;

public class TraderRenderer extends BipedEntityRenderer<TraderEntity, PlayerEntityModel<TraderEntity>> {
    private static final Identifier TEXTURE = ModContent.id("textures/entity/trader.png");

    public TraderRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER), false), 0.5f);
    }

    @Override
    public Identifier getTexture(TraderEntity entity) { return TEXTURE; }
}
