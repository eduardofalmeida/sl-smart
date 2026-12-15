package com.slsmart.realtime;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class StoreRealtimeDispatcher {

    private final SimpMessagingTemplate messaging;

    public StoreRealtimeDispatcher(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onStoreEvent(StoreRealtimeEvent event) {
        messaging.convertAndSend("/topic/store." + event.storeId() + "." + event.topic(), event.payload());
    }
}
