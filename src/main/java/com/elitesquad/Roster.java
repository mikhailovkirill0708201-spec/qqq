package com.elitesquad;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Список бойцов игрока. Хранится в данных игрока, поэтому лимит работает и для выгруженных чанков. */
public final class Roster {
    public static final int LIMIT = 3;

    private static final AttachmentType<List<String>> TYPE = AttachmentRegistry.create(
            EliteSquad.id("roster"),
            builder -> builder.persistent(Codec.STRING.listOf()).copyOnDeath());

    public static void init() {
    }

    public static int size(ServerPlayerEntity player) {
        return player.getAttachedOrElse(TYPE, List.of()).size();
    }

    public static void add(ServerPlayerEntity player, UUID id) {
        List<String> list = new ArrayList<>(player.getAttachedOrElse(TYPE, List.of()));
        list.add(id.toString());
        player.setAttached(TYPE, List.copyOf(list));
    }

    public static void remove(ServerPlayerEntity player, UUID id) {
        List<String> list = new ArrayList<>(player.getAttachedOrElse(TYPE, List.of()));
        list.remove(id.toString());
        player.setAttached(TYPE, List.copyOf(list));
    }
}
