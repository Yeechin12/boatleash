package com.boatleash;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Items;

public final class LeashHelper {

    private static final String TAG_HOLDER = "boatleash_holder";

    private LeashHelper() {
    }

    public static boolean hasHolder(Boat boat) {
        return boat.getPersistentData().hasUUID(TAG_HOLDER);
    }

    public static Entity getHolder(Boat boat) {
        if (!hasHolder(boat) || !(boat.level() instanceof ServerLevel level)) {
            return null;
        }
        return level.getEntity(boat.getPersistentData().getUUID(TAG_HOLDER));
    }

    public static void setHolder(Boat boat, Entity holder) {
        boat.getPersistentData().putUUID(TAG_HOLDER, holder.getUUID());
        LeashNetwork.sendToTracking(boat, new LeashNetwork.SyncLeashPacket(boat.getId(), holder.getId()));
    }

    public static void clearHolder(Boat boat, boolean dropLead) {
        if (hasHolder(boat) && dropLead) {
            boat.spawnAtLocation(Items.LEAD);
        }
        boat.getPersistentData().remove(TAG_HOLDER);
        LeashNetwork.sendToTracking(boat, new LeashNetwork.SyncLeashPacket(boat.getId(), -1));
    }
}
