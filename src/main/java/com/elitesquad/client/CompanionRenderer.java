package com.elitesquad.client;

import com.elitesquad.entity.CompanionEntity;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.EquipmentModelData;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

public class CompanionRenderer
        extends BipedEntityRenderer<CompanionEntity, CompanionRenderState, BipedEntityModel<CompanionRenderState>> {
    // Стандартные скины игрока из самой игры: свои текстуры не нужны
    private static final Identifier[] SKINS = {
            Identifier.ofVanilla("textures/entity/player/wide/steve.png"),
            Identifier.ofVanilla("textures/entity/player/wide/kai.png"),
            Identifier.ofVanilla("textures/entity/player/wide/efe.png")};
    private static final Formatting[] COLORS = {Formatting.RED, Formatting.GREEN, Formatting.AQUA};

    public CompanionRenderer(EntityRendererFactory.Context context) {
        super(context, new BipedEntityModel<>(context.getPart(EntityModelLayers.PLAYER)), 0.5f);
        addFeature(new ArmorFeatureRenderer<>(this,
                EquipmentModelData.mapToEntityModel(EntityModelLayers.PLAYER_EQUIPMENT,
                        context.getEntityModels(), BipedEntityModel<CompanionRenderState>::new),
                context.getEquipmentRenderer()));
    }

    @Override
    public CompanionRenderState createRenderState() {
        return new CompanionRenderState();
    }

    @Override
    protected boolean hasLabel(CompanionEntity entity, double squaredDistance) {
        return squaredDistance < 32 * 32;
    }

    @Override
    public void updateRenderState(CompanionEntity entity, CompanionRenderState state, float tickDelta) {
        super.updateRenderState(entity, state, tickDelta);
        state.role = entity.getRole().ordinal();
        if (state.displayName == null) return;

        float ratio = Math.max(0, Math.min(1, entity.getHealth() / entity.getMaxHealth()));
        int filled = (int) Math.ceil(ratio * 10);
        Formatting hp = ratio > 0.6f ? Formatting.GREEN : ratio > 0.3f ? Formatting.YELLOW : Formatting.RED;
        state.displayName = Text.literal("[Ур. " + entity.getRank() + "] " + entity.getRole().title + " ")
                .formatted(COLORS[state.role])
                .append(Text.literal("|".repeat(filled)).formatted(hp))
                .append(Text.literal("|".repeat(10 - filled)).formatted(Formatting.DARK_GRAY))
                .append(Text.literal(" " + (int) Math.ceil(entity.getHealth())).formatted(Formatting.WHITE));
    }

    @Override
    public Identifier getTexture(CompanionRenderState state) {
        return SKINS[state.role];
    }
}
