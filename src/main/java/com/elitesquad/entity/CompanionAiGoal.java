package com.elitesquad.entity;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/** Весь ИИ бойца: бой, добыча, следование и охрана. */
public class CompanionAiGoal extends Goal {
    private final CompanionEntity self;
    private final Set<BlockPos> skipped = new HashSet<>();
    private LivingEntity target;
    private BlockPos ore;
    private int cooldown, mining, stuck, skipReset;

    public CompanionAiGoal(CompanionEntity self) {
        this.self = self;
        setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        return true;
    }

    @Override
    public boolean shouldContinue() {
        return true;
    }

    @Override
    public boolean shouldRunEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        ServerPlayerEntity owner = self.getOwnerPlayer();
        if (owner == null || owner.getEntityWorld() != self.getEntityWorld() || owner.isSpectator()) {
            self.getNavigation().stop();
            return;
        }
        ServerWorld world = (ServerWorld) self.getEntityWorld();
        BlockPos guard = self.getGuardPos();
        if (cooldown > 0) cooldown--;

        // Слишком далеко от хозяина: телепортируемся к нему
        if (guard == null && self.squaredDistanceTo(owner) > 24 * 24 && owner.isOnGround()) {
            self.requestTeleport(owner.getX(), owner.getY(), owner.getZ());
            self.getNavigation().stop();
            target = null;
            ore = null;
            return;
        }

        if (self.age % 10 == 0 || (target != null && !target.isAlive())) target = findTarget(world, owner, guard);

        if (target != null && target.isAlive()) {
            fight(world);
        } else if (self.getRole() == CompanionEntity.Role.MINER && mine(world, owner, guard)) {
            return;
        } else if (guard != null) {
            if (self.squaredDistanceTo(guard.getX() + 0.5, guard.getY(), guard.getZ() + 0.5) > 4) {
                self.getNavigation().startMovingTo(guard.getX() + 0.5, guard.getY(), guard.getZ() + 0.5, 1.0);
            }
        } else if (self.squaredDistanceTo(owner) > 16) {
            self.getNavigation().startMovingTo(owner, 1.15);
        } else {
            self.getNavigation().stop();
            self.getLookControl().lookAt(owner, 30, 30);
        }
    }

    private LivingEntity findTarget(ServerWorld world, ServerPlayerEntity owner, BlockPos guard) {
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        CompanionEntity.Role role = self.getRole();
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, self.getBoundingBox().expand(20, 8, 20),
                e -> e.isAlive() && e instanceof Monster)) {
            double toSelf = self.squaredDistanceTo(e);
            double toPost = guard == null ? owner.squaredDistanceTo(e)
                    : e.squaredDistanceTo(guard.getX() + 0.5, guard.getY(), guard.getZ() + 0.5);
            boolean threat = e == owner.getAttacker() || (e instanceof MobEntity m && m.getTarget() == owner);
            boolean hunting = e instanceof MobEntity m && m.getTarget() == self;
            boolean priority = e.getType() == EntityType.CREEPER || e.getType() == EntityType.SKELETON
                    || e.getType() == EntityType.STRAY || e.getType() == EntityType.BOGGED;
            double score;
            if (role == CompanionEntity.Role.KNIGHT) {
                if (!threat && !hunting && toPost > 64 && toSelf > 64) continue;
                score = toSelf - (threat ? 10000 : 0);
            } else if (role == CompanionEntity.Role.ARCHER) {
                if (!self.canSee(e)) continue;
                score = toSelf - (priority ? 10000 : 0) - (threat ? 5000 : 0);
            } else {
                if (!hunting || toSelf > 16) continue; // шахтёр только обороняется
                score = toSelf;
            }
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    private void fight(ServerWorld world) {
        self.getLookControl().lookAt(target, 30, 30);
        double dist = self.squaredDistanceTo(target);
        if (self.getRole() != CompanionEntity.Role.ARCHER) {
            self.getNavigation().startMovingTo(target, 1.25);
            double reach = 2.2 + target.getWidth() / 2;
            if (dist <= reach * reach && cooldown == 0 && self.canSee(target)) {
                self.swingHand(Hand.MAIN_HAND);
                self.tryAttack(world, target);
                cooldown = 20;
            }
            return;
        }
        if (dist < 7 * 7) { // держим дистанцию
            double dx = self.getX() - target.getX(), dz = self.getZ() - target.getZ();
            double len = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));
            self.getNavigation().startMovingTo(self.getX() + dx / len * 5, self.getY(), self.getZ() + dz / len * 5, 1.2);
        } else if (dist > 15 * 15 || !self.canSee(target)) {
            self.getNavigation().startMovingTo(target, 1.0);
        } else {
            self.getNavigation().stop();
        }
        if (cooldown == 0 && dist < 20 * 20 && self.canSee(target)) {
            ArrowEntity arrow = new ArrowEntity(world, self, new ItemStack(Items.ARROW), self.getMainHandStack());
            double dx = target.getX() - self.getX();
            double dz = target.getZ() - self.getZ();
            double dy = target.getBodyY(0.33) - arrow.getY();
            arrow.setVelocity(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.2, dz, 1.6f, 4 - self.getRank());
            arrow.setDamage(1.5 + self.getRank() * 0.75);
            world.spawnEntity(arrow);
            world.playSound(null, self.getBlockPos(), SoundEvents.ENTITY_ARROW_SHOOT, SoundCategory.NEUTRAL, 1.0f, 1.0f);
            self.swingHand(Hand.MAIN_HAND);
            cooldown = 40 - self.getRank() * 5;
        }
    }

    /** true, если шахтёр занят рудой. */
    private boolean mine(ServerWorld world, ServerPlayerEntity owner, BlockPos guard) {
        if (!owner.getAbilities().allowModifyWorld) return false; // режим приключения
        BlockPos center = guard != null ? guard : owner.getBlockPos();
        if (++skipReset > 600) {
            skipped.clear();
            skipReset = 0;
        }
        if (ore != null && (!isOre(world.getBlockState(ore)) || !ore.isWithinDistance(center, 12))) ore = null;
        if (ore == null) {
            if (self.age % 20 != 0) return false;
            for (BlockPos pos : BlockPos.iterateOutwards(center, 10, 6, 10)) {
                if (!skipped.contains(pos) && isOre(world.getBlockState(pos)) && isExposed(world, pos)) {
                    ore = pos.toImmutable();
                    mining = 0;
                    stuck = 0;
                    break;
                }
            }
            if (ore == null) return false;
        }
        double x = ore.getX() + 0.5, y = ore.getY() + 0.5, z = ore.getZ() + 0.5;
        self.getLookControl().lookAt(x, y, z);
        if (self.getEyePos().squaredDistanceTo(x, y, z) > 4.0 * 4.0) {
            self.getNavigation().startMovingTo(x, ore.getY(), z, 1.0);
            if (++stuck > 100) { // не дойти: пропускаем
                skipped.add(ore);
                ore = null;
            }
            return true;
        }
        self.getNavigation().stop();
        if (++mining % 6 == 0) self.swingHand(Hand.MAIN_HAND);
        if (mining >= 40 - self.getRank() * 8) {
            BlockState state = world.getBlockState(ore);
            var drops = Block.getDroppedStacks(state, world, ore, world.getBlockEntity(ore), self, self.getMainHandStack());
            if (world.breakBlock(ore, false, self)) {
                for (ItemStack drop : drops) {
                    ItemStack rest = self.getLoot().addStack(drop);
                    if (!rest.isEmpty()) self.dropStack(world, rest);
                }
                self.addProgress();
            }
            ore = null;
        }
        return true;
    }

    private static boolean isExposed(ServerWorld world, BlockPos pos) {
        for (Direction d : Direction.values()) {
            BlockPos side = pos.offset(d);
            if (world.getBlockState(side).getCollisionShape(world, side).isEmpty()) return true;
        }
        return false;
    }

    private static boolean isOre(BlockState state) {
        return state.isIn(BlockTags.COAL_ORES) || state.isIn(BlockTags.IRON_ORES)
                || state.isIn(BlockTags.GOLD_ORES) || state.isIn(BlockTags.DIAMOND_ORES)
                || state.isIn(BlockTags.REDSTONE_ORES) || state.isIn(BlockTags.EMERALD_ORES);
    }
}
