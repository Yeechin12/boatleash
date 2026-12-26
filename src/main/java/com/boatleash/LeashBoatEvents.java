package com.boatleash;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = BoatLeashMod.MODID)
public final class LeashBoatEvents {

    private static final double LEASH_RANGE = 7.0D;
    private static final float BREAK_DISTANCE = 10.0F;
    private static final float PULL_DISTANCE = 5.0F;

    private static final Map<Boat, Entity> RESOLVED_HOLDERS = new WeakHashMap<>();

    private LeashBoatEvents() {
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        Player player = event.getEntity();
        ItemStack stack = player.getItemInHand(event.getHand());
        if (!stack.is(Items.LEAD)) {
            return;
        }
        if (target instanceof Boat boat) {
            if (LeashHelper.hasHolder(boat)) {
                return;
            }
            if (!event.getLevel().isClientSide) {
                LeashHelper.setHolder(boat, player);
                stack.shrink(1);
            }
        } else if (target instanceof AbstractVillager villager) {
            if (villager.isLeashed()) {
                return;
            }
            if (!event.getLevel().isClientSide) {
                villager.setLeashedTo(player, true);
                stack.shrink(1);
            }
        } else {
            return;
        }
        event.getLevel().playSound(player, target, SoundEvents.LEASH_KNOT_PLACE, SoundSource.NEUTRAL, 1.0F, 1.0F);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onFenceInteract(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack stack = player.getItemInHand(event.getHand());
        if (!stack.is(Items.LEAD)) {
            return;
        }
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!(level.getBlockState(pos).getBlock() instanceof FenceBlock)) {
            return;
        }
        List<Boat> boats = level.getEntitiesOfClass(Boat.class, new AABB(pos).inflate(LEASH_RANGE),
                boat -> LeashHelper.getHolder(boat) == player);
        List<Mob> mobs = level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(LEASH_RANGE),
                mob -> mob.getLeashHolder() == player);
        if (boats.isEmpty() && mobs.isEmpty()) {
            return;
        }
        if (!level.isClientSide) {
            LeashFenceKnotEntity knot = LeashFenceKnotEntity.getOrCreateKnot(level, pos);
            knot.playPlacementSound();
            for (Boat boat : boats) {
                LeashHelper.setHolder(boat, knot);
                RESOLVED_HOLDERS.put(boat, knot);
            }
            for (Mob mob : mobs) {
                mob.setLeashedTo(knot, true);
            }
            stack.shrink(1);
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof Boat boat && event.getEntity() instanceof ServerPlayer player
                && LeashHelper.hasHolder(boat)) {
            Entity holder = LeashHelper.getHolder(boat);
            LeashNetwork.sendToPlayer(player,
                    new LeashNetwork.SyncLeashPacket(boat.getId(), holder == null ? -1 : holder.getId()));
        }
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) {
            return;
        }
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof Boat boat && LeashHelper.hasHolder(boat)) {
                tickLeash(boat);
            }
        }
    }

    private static void tickLeash(Boat boat) {
        Entity holder = LeashHelper.getHolder(boat);
        if (holder == null) {
            if (RESOLVED_HOLDERS.containsKey(boat)) {
                RESOLVED_HOLDERS.remove(boat);
                dropLeash(boat);
            }
            return;
        }
        RESOLVED_HOLDERS.put(boat, holder);
        if (!holder.isAlive() || holder.level() != boat.level()) {
            RESOLVED_HOLDERS.remove(boat);
            dropLeash(boat);
            return;
        }
        float dist = boat.distanceTo(holder);
        if (dist > BREAK_DISTANCE) {
            RESOLVED_HOLDERS.remove(boat);
            dropLeash(boat);
            return;
        }
        if (dist > PULL_DISTANCE) {
            double dx = (holder.getX() - boat.getX()) / (double) dist;
            double dy = (holder.getY() - boat.getY()) / (double) dist;
            double dz = (holder.getZ() - boat.getZ()) / (double) dist;
            Vec3 motion = boat.getDeltaMovement();
            boat.setDeltaMovement(motion.add(
                    Math.copySign(dx * dx * 0.4D, dx),
                    Math.copySign(dy * dy * 0.2D, dy),
                    Math.copySign(dz * dz * 0.4D, dz)));
            boat.hurtMarked = true;
        }
    }

    private static void dropLeash(Boat boat) {
        LeashHelper.clearHolder(boat, true);
        boat.level().playSound(null, boat, SoundEvents.LEASH_KNOT_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
    }
}
