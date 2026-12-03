package com.estatevista.notification.controller;

import java.util.UUID;

import com.estatevista.common.response.ApiResponse;
import com.estatevista.notification.dto.BulkReadResponse;
import com.estatevista.notification.dto.NotificationCountResponse;
import com.estatevista.notification.dto.NotificationPageResponse;
import com.estatevista.notification.dto.NotificationResponse;
import com.estatevista.notification.service.NotificationService;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stage 8.3 recipient-owned notification REST surface.
 *
 * <p>Only the four approved routes exist. Literal routes are declared before
 * the variable notification-ID route. Identity is taken only from the trusted
 * authentication; no client field can select a recipient or scope.</p>
 */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<NotificationPageResponse> list(
            Authentication authentication,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            @RequestParam(name = "isRead", required = false) Boolean isRead) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(service.list(authentication, page, size, isRead));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<NotificationCountResponse>> unreadCount(
            Authentication authentication) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.unreadCount(authentication)));
    }

    @PatchMapping("/read-all")
    public ResponseEntity<ApiResponse<BulkReadResponse>> markAllRead(
            Authentication authentication) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.markAllRead(authentication)));
    }

    @PatchMapping("/{notificationId}/read")
    public ResponseEntity<ApiResponse<NotificationResponse>> markRead(
            Authentication authentication,
            @PathVariable UUID notificationId) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.markRead(authentication, notificationId)));
    }
}
