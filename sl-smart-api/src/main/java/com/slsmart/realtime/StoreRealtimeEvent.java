package com.slsmart.realtime;

import java.util.UUID;

public record StoreRealtimeEvent(UUID storeId, String topic, Object payload) {

    public static StoreRealtimeEvent kitchen(UUID storeId, Object payload) {
        return new StoreRealtimeEvent(storeId, "kitchen", payload);
    }

    public static StoreRealtimeEvent floor(UUID storeId, Object payload) {
        return new StoreRealtimeEvent(storeId, "floor", payload);
    }

    public static StoreRealtimeEvent delivery(UUID storeId, Object payload) {
        return new StoreRealtimeEvent(storeId, "delivery", payload);
    }
}
