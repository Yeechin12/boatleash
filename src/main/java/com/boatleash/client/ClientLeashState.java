package com.boatleash.client;

import net.minecraft.world.entity.Entity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientLeashState {

    private static final Map<Integer, Integer> HOLDERS = new ConcurrentHashMap<>();

    private ClientLeashState() {
    }

    public static void update(int boatId, int holderId) {
        if (holderId < 0) {
            HOLDERS.remove(boatId);
        } else {
            HOLDERS.put(boatId, holderId);
        }
    }

    public static Entity getHolder(Entity boat) {
        Integer holderId = HOLDERS.get(boat.getId());
        if (holderId == null) {
            return null;
        }
        return boat.level().getEntity(holderId);
    }

    public static void clear() {
        HOLDERS.clear();
    }
}
