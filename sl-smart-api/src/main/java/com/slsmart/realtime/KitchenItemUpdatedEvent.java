package com.slsmart.realtime;

import com.slsmart.dining.domain.TabItemStatus;
import java.util.UUID;

public record KitchenItemUpdatedEvent(UUID tabId, UUID tabItemId, TabItemStatus status) {
}
