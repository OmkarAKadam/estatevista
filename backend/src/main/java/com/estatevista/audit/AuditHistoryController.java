package com.estatevista.audit;

import java.time.Instant;
import java.util.UUID;

import com.estatevista.audit.AuditHistoryService.Entry;
import com.estatevista.audit.AuditHistoryService.Scope;
import com.estatevista.property.dto.PagedResponse;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/audit-history")
public class AuditHistoryController {
    private final AuditHistoryService history;

    public AuditHistoryController(AuditHistoryService history) {
        this.history = history;
    }

    @GetMapping
    public PagedResponse<Entry> list(Authentication authentication,
            @RequestParam(defaultValue = "ADMINISTRATIVE") Scope scope,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID actorId, @RequestParam(required = false) String action,
            @RequestParam(required = false) String entityType, @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        return history.history(authentication, scope, page, size, actorId, action, entityType, from, to);
    }
}
