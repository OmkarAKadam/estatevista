package com.estatevista.workflow;

import java.util.UUID;

/** Published synchronously by the existing lifecycle transaction. */
public record WorkflowAvailabilityChanged(UUID propertyId, UUID accountId, String reason) {
    public static WorkflowAvailabilityChanged property(UUID propertyId, String reason) {
        return new WorkflowAvailabilityChanged(propertyId, null, reason);
    }

    public static WorkflowAvailabilityChanged account(UUID accountId, String reason) {
        return new WorkflowAvailabilityChanged(null, accountId, reason);
    }
}
