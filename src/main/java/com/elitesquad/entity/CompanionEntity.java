package com.elitesquad.entity;

import com.elitesquad.Roster;
import com.elitesquad.net.Packets;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.UUID;

public class CompanionEntity extends PathAwareEntity {
    public enum Role {
        KNIGHT("Рыцарь", 30), ARCHER("Разведчик", 22), MINER("Шахтёр", 26);

        public final String title;
        public final int health;

        Role(String title, int health) {
            this.title = title;
            this.health = health;
        }
    }

    private static final TrackedData<Integer> ROLE =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> RANK =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private final SimpleInventory loot = new SimpleInventory(27);
    private UUID owner;
    private int progress;
    private BlockPos guardPos;

    public CompanionEntity(EntityType<? extends CompanionEntity> type, World world) {
        super(type, world);
        setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.MAX_HEALTH, 30)
                .add(EntityAttributes.MOVEMENT_SPEED, 0.3)
                .add(EntityAttributes.ATTACK_DAMAGE, 5)
                .add(EntityAttributes.FOLLOW_RANGE, 32);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(ROLE, 0);
        builder.add(RANK, 1);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(1, new CompanionAiGoal(this));
    }

    public void setup(UUID ownerId, Role role) {
        owner = ownerId;
        dataTracker.set(ROLE, role.ordinal());
        applyRank();
        setHealth(getMaxHealth());
    }

    private void applyRank() {
        int rank = getRank();
        Role role = getRole();
        getAttributeInstance(EntityAttributes.MAX_HEALTH).setBaseValue(role.health + (rank - 1) * 10);
        getAttributeInstance(EntityAttributes.ATTACK_DAMAGE).setBaseValue(3 + rank * 2);
        Item[] armor = switch (rank) {
            case 1 -> new Item[]{Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS};
            case 2 -> new Item[]{Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS};
            default -> new Item[]{Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS};
        };
        equip(EquipmentSlot.HEAD, armor[0]);
        equip(EquipmentSlot.CHEST, armor[1]);
        equip(EquipmentSlot.LEGS, armor[2]);
        equip(EquipmentSlot.FEET, armor[3]);
        equip(EquipmentSlot.MAINHAND, switch (role) {
            case KNIGHT -> Items.IRON_SWORD;
            case ARCHER -> Items.BOW;
            case MINER -> Items.IRON_PICKAXE;
        });
        if (role == Role.KNIGHT) equip(EquipmentSlot.OFFHAND, Items.SHIELD);
    }

    private void equip(EquipmentSlot slot, Item item) {
        equipStack(slot, new ItemStack(item));
        setEquipmentDropChance(slot, 0.0f); // защита от фарма брони
    }

    /** +1 к счётчику убийств или руды; на порогах повышает ранг. */
    public void addProgress() {
        progress++;
        int second = getRole() == Role.MINER ? 15 : 10;
        int third = getRole() == Role.MINER ? 35 : 25;
        int rank = progress >= third ? 3 : progress >= second ? 2 : 1;
        if (rank <= getRank() || !(getEntityWorld() instanceof ServerWorld world)) return;

        dataTracker.set(RANK, rank);
        applyRank();
        setHealth(getMaxHealth());

        LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(world, SpawnReason.TRIGGERED);
        if (bolt != null) {
            bolt.setCosmetic(true); // только визуал: без урона и огня
            bolt.setPosition(getX(), getY(), getZ());
            world.spawnEntity(bolt);
        }
        world.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING, getX(), getY() + 1, getZ(), 60, 0.5, 0.8, 0.5, 0.3);
        world.playSound(null, getBlockPos(), SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.NEUTRAL, 1.0f, 1.0f);
        ServerPlayerEntity player = getOwnerPlayer();
        if (player != null) {
            player.sendMessage(net.minecraft.text.Text.literal("§6" + getRole().title + " достиг уровня " + rank + "!"), false);
        }
    }

    public ServerPlayerEntity getOwnerPlayer() {
        if (owner == null || !(getEntityWorld() instanceof ServerWorld world)) return null;
        return world.getServer().getPlayerManager().getPlayer(owner);
    }

    public boolean isOwner(PlayerEntity player) {
        return player.getUuid().equals(owner);
    }

    public Role getRole() {
        return Role.values()[Math.floorMod(dataTracker.get(ROLE), Role.values().length)];
    }

    public int getRank() {
        return dataTracker.get(RANK);
    }

    public BlockPos getGuardPos() {
        return guardPos;
    }

    public SimpleInventory getLoot() {
        return loot;
    }

    public void follow() {
        guardPos = null;
    }

    public void guard() {
        guardPos = getBlockPos();
        getNavigation().stop();
    }

    /** Переносит добычу игроку; что не поместилось, остаётся у бойца. */
    public int giveLoot(ServerPlayerEntity player) {
        int moved = 0;
        for (int i = 0; i < loot.size(); i++) {
            ItemStack stack = loot.getStack(i);
            if (stack.isEmpty()) continue;
            int before = stack.getCount();
            player.getInventory().insertStack(stack);
            moved += before - stack.getCount();
        }
        loot.markDirty();
        return moved;
    }

    public void dropLoot() {
        if (!(getEntityWorld() instanceof ServerWorld world)) return;
        for (int i = 0; i < loot.size(); i++) {
            ItemStack stack = loot.removeStack(i);
            if (!stack.isEmpty()) dropStack(world, stack);
        }
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        if (player instanceof ServerPlayerEntity serverPlayer && isOwner(player)) {
            int items = 0;
            for (int i = 0; i < loot.size(); i++) items += loot.getStack(i).getCount();
            ServerPlayNetworking.send(serverPlayer,
                    new Packets.OrdersMenu(getId(), getRole().ordinal(), getRank(), progress, items));
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public void tickMovement() {
        tickHandSwing();
        super.tickMovement();
        if (!(getEntityWorld() instanceof ServerWorld world)) return;
        if (age % 10 == 0) {
            var particle = getRank() == 3 ? ParticleTypes.END_ROD
                    : getRank() == 2 ? ParticleTypes.WAX_OFF : ParticleTypes.WAX_ON;
            world.spawnParticles(particle, getX(), getY() + 0.15, getZ(), 2, 0.35, 0.05, 0.35, 0.01);
        }
        if (age % 40 == 0 && getAttacker() == null && getHealth() < getMaxHealth()) heal(1.0f);
    }

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        if (!source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (getOwnerPlayer() == null) return false; // владелец не в сети
            if (source.getAttacker() instanceof PlayerEntity p && isOwner(p)) return false;
            if (source.getAttacker() instanceof CompanionEntity) return false;
            if (getRole() == Role.KNIGHT) amount *= 0.7f; // щит
        }
        return super.damage(world, source, amount);
    }

    @Override
    public void onDeath(DamageSource source) {
        ServerPlayerEntity player = getOwnerPlayer();
        if (player != null) {
            Roster.remove(player, getUuid());
            player.sendMessage(net.minecraft.text.Text.literal("§c" + getRole().title + " пал в бою"), false);
        }
        dropLoot();
        super.onDeath(source);
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    protected void writeCustomData(WriteView view) {
        super.writeCustomData(view);
        if (owner != null) view.putString("SquadOwner", owner.toString());
        view.putInt("SquadRole", getRole().ordinal());
        view.putInt("SquadRank", getRank());
        view.putInt("SquadProgress", progress);
        if (guardPos != null) view.putLong("SquadGuard", guardPos.asLong());
        Inventories.writeData(view.get("SquadLoot"), loot.getHeldStacks());
    }

    @Override
    protected void readCustomData(ReadView view) {
        super.readCustomData(view);
        String id = view.getString("SquadOwner", "");
        owner = id.isEmpty() ? null : UUID.fromString(id);
        dataTracker.set(ROLE, view.getInt("SquadRole", 0));
        dataTracker.set(RANK, view.getInt("SquadRank", 1));
        progress = view.getInt("SquadProgress", 0);
        long guard = view.getLong("SquadGuard", Long.MIN_VALUE);
        guardPos = guard == Long.MIN_VALUE ? null : BlockPos.fromLong(guard);
        Inventories.readData(view.getReadView("SquadLoot"), loot.getHeldStacks());
    }
}
