package com.elitesquad.net;

import com.elitesquad.EliteSquad;
import com.elitesquad.Roster;
import com.elitesquad.entity.CompanionEntity;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;

public final class Packets {
    public static final int FOLLOW = 0, GUARD = 1, LOOT = 2, DISMISS = 3;

    /** C2S: игрок нажал G. */
    public record RequestMenu(int unused) implements CustomPayload {
        public static final Id<RequestMenu> ID = new Id<>(EliteSquad.id("request_menu"));
        public static final PacketCodec<RegistryByteBuf, RequestMenu> CODEC =
                PacketCodec.tuple(PacketCodecs.VAR_INT, RequestMenu::unused, RequestMenu::new);
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** S2C: открыть меню призыва. */
    public record SummonMenu(int count) implements CustomPayload {
        public static final Id<SummonMenu> ID = new Id<>(EliteSquad.id("summon_menu"));
        public static final PacketCodec<RegistryByteBuf, SummonMenu> CODEC =
                PacketCodec.tuple(PacketCodecs.VAR_INT, SummonMenu::count, SummonMenu::new);
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** C2S: призвать бойца. */
    public record Summon(int role) implements CustomPayload {
        public static final Id<Summon> ID = new Id<>(EliteSquad.id("summon"));
        public static final PacketCodec<RegistryByteBuf, Summon> CODEC =
                PacketCodec.tuple(PacketCodecs.VAR_INT, Summon::role, Summon::new);
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** S2C: открыть меню приказов. */
    public record OrdersMenu(int entityId, int role, int level, int progress, int items) implements CustomPayload {
        public static final Id<OrdersMenu> ID = new Id<>(EliteSquad.id("orders_menu"));
        public static final PacketCodec<RegistryByteBuf, OrdersMenu> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, OrdersMenu::entityId,
                PacketCodecs.VAR_INT, OrdersMenu::role,
                PacketCodecs.VAR_INT, OrdersMenu::level,
                PacketCodecs.VAR_INT, OrdersMenu::progress,
                PacketCodecs.VAR_INT, OrdersMenu::items,
                OrdersMenu::new);
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** C2S: приказ бойцу. */
    public record Order(int entityId, int action) implements CustomPayload {
        public static final Id<Order> ID = new Id<>(EliteSquad.id("order"));
        public static final PacketCodec<RegistryByteBuf, Order> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, Order::entityId,
                PacketCodecs.VAR_INT, Order::action,
                Order::new);
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    public static void register() {
        Roster.init();
        PayloadTypeRegistry.playC2S().register(RequestMenu.ID, RequestMenu.CODEC);
        PayloadTypeRegistry.playC2S().register(Summon.ID, Summon.CODEC);
        PayloadTypeRegistry.playC2S().register(Order.ID, Order.CODEC);
        PayloadTypeRegistry.playS2C().register(SummonMenu.ID, SummonMenu.CODEC);
        PayloadTypeRegistry.playS2C().register(OrdersMenu.ID, OrdersMenu.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(RequestMenu.ID, (payload, context) ->
                ServerPlayNetworking.send(context.player(), new SummonMenu(Roster.size(context.player()))));
        ServerPlayNetworking.registerGlobalReceiver(Summon.ID, (payload, context) ->
                summon(context.player(), payload.role()));
        ServerPlayNetworking.registerGlobalReceiver(Order.ID, (payload, context) ->
                order(context.player(), payload));
    }

    private static void summon(ServerPlayerEntity player, int roleId) {
        if (player.isSpectator() || !player.isAlive()) return;
        if (roleId < 0 || roleId >= CompanionEntity.Role.values().length) return;
        if (Roster.size(player) >= Roster.LIMIT) {
            player.sendMessage(Text.literal("§cОтряд полон (максимум 3 бойца)"), true);
            return;
        }
        ServerWorld world = (ServerWorld) player.getEntityWorld();
        CompanionEntity c = EliteSquad.COMPANION.create(world, SpawnReason.MOB_SUMMONED);
        if (c == null) return;
        c.setPosition(player.getX(), player.getY(), player.getZ());
        c.setYaw(player.getYaw());
        c.setup(player.getUuid(), CompanionEntity.Role.values()[roleId]);
        if (world.spawnEntity(c)) {
            Roster.add(player, c.getUuid());
            player.sendMessage(Text.literal("§aВ отряд вступил: " + c.getRole().title), true);
        }
    }

    private static void order(ServerPlayerEntity player, Order order) {
        Entity entity = ((ServerWorld) player.getEntityWorld()).getEntityById(order.entityId());
        // Сервер проверяет всё сам: владельца, дистанцию и само действие
        if (!(entity instanceof CompanionEntity c) || !c.isAlive() || !c.isOwner(player)
                || player.squaredDistanceTo(c) > 64 * 64) return;
        switch (order.action()) {
            case FOLLOW -> {
                c.follow();
                player.sendMessage(Text.literal("§eСледую за вами!"), true);
            }
            case GUARD -> {
                c.guard();
                player.sendMessage(Text.literal("§eОхраняю эту точку!"), true);
            }
            case LOOT -> {
                int moved = c.giveLoot(player);
                player.sendMessage(Text.literal("§aПолучено предметов: " + moved), true);
            }
            case DISMISS -> {
                c.giveLoot(player);
                c.dropLoot();
                Roster.remove(player, c.getUuid());
                c.discard();
                player.sendMessage(Text.literal("§7Боец распущен"), true);
            }
            default -> {
            }
        }
    }
}
