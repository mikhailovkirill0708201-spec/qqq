package com.elitesquad;

import com.elitesquad.entity.CompanionEntity;
import com.elitesquad.net.Packets;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;

public class EliteSquad implements ModInitializer {
    public static final String MOD_ID = "elitesquad";
    public static EntityType<CompanionEntity> COMPANION;

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        RegistryKey<EntityType<?>> key = RegistryKey.of(RegistryKeys.ENTITY_TYPE, id("companion"));
        COMPANION = Registry.register(Registries.ENTITY_TYPE, key,
                EntityType.Builder.<CompanionEntity>create(CompanionEntity::new, SpawnGroup.MISC)
                        .dimensions(0.6f, 1.95f)
                        .maxTrackingRange(10)
                        .build(key));
        FabricDefaultAttributeRegistry.register(COMPANION, CompanionEntity.createAttributes());

        Packets.register();

        // Спутники и их стрелы не ранят игроков и других бойцов
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(source.getAttacker() instanceof CompanionEntity
                        && (entity instanceof PlayerEntity || entity instanceof CompanionEntity)));

        // Опыт за убитых врагов (кроме шахтёра: он растёт за руду)
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof Monster && source.getAttacker() instanceof CompanionEntity c
                    && c.getRole() != CompanionEntity.Role.MINER) {
                c.addProgress();
            }
        });
    }
}
