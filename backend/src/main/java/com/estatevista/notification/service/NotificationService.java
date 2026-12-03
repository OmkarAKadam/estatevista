package com.estatevista.notification.service;

import java.time.Instant;
import java.util.UUID;

import com.estatevista.authorization.AccountAuthorizationService;
import com.estatevista.authorization.AuthenticatedAccount;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.notification.dto.BulkReadResponse;
import com.estatevista.notification.dto.NotificationCountResponse;
import com.estatevista.notification.dto.NotificationPageResponse;
import com.estatevista.notification.dto.NotificationResponse;
import com.estatevista.notification.dto.NotificationResponseMapper;
import com.estatevista.notification.entity.Notification;
import com.estatevista.notification.event.NotificationEvent;
import com.estatevista.notification.repository.NotificationRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Authoritative recipient-owned notification reads and read-state mutations.
 *
 * <p>The authenticated principal is the only recipient source. Read transitions
 * use conditional single-statement updates so repeated requests preserve the
 * first timestamp and bulk operations have a defined snapshot boundary. Realtime
 * events are registered for after-commit delivery and are recovery hints only.</p>
 */
@Service
public class NotificationService {

    private static final int MAX_SIZE = 50;
    private static final Sort ORDER = Sort.by(Sort.Direction.DESC, "createdAt")
            .and(Sort.by(Sort.Direction.DESC, "id"));

    private final NotificationRepository notifications;
    private final AccountAuthorizationService accounts;
    private final NotificationRealtimePublisher publisher;

    public NotificationService(
            NotificationRepository notifications,
            AccountAuthorizationService accounts,
            NotificationRealtimePublisher publisher) {
        this.notifications = notifications;
        this.accounts = accounts;
        this.publisher = publisher;
    }

    @Transactional(readOnly = true)
    public NotificationPageResponse list(
            Authentication authentication, int page, int size, Boolean isRead) {
        AuthenticatedAccount account = accounts.requireActive(authentication);
        validatePaging(page, size);
        PageableFactory factory = new PageableFactory(page, size);
        Page<Notification> result = isRead == null
                ? notifications.findByRecipient_Id(account.id(), factory.pageable())
                : notifications.findByRecipient_IdAndIsRead(account.id(), isRead, factory.pageable());
        return NotificationPageResponse.of(result);
    }

    @Transactional(readOnly = true)
    public NotificationCountResponse unreadCount(Authentication authentication) {
        AuthenticatedAccount account = accounts.requireActive(authentication);
        return new NotificationCountResponse(
                notifications.countByRecipient_IdAndIsRead(account.id(), false));
    }

    @Transactional
    public NotificationResponse markRead(Authentication authentication, UUID notificationId) {
        AuthenticatedAccount account = accounts.requireActive(authentication);
        if (notificationId == null) {
            throw forbidden();
        }
        // Resolve before the conditional update so a foreign or nonexistent ID and
        // an already-read own ID can be distinguished without disclosing existence.
        notifications.findByIdAndRecipient_Id(notificationId, account.id())
                .orElseThrow(NotificationService::forbidden);

        Instant now = Instant.now();
        int updated = notifications.markOneReadIfUnread(notificationId, account.id(), now);
        Notification current = notifications.findByIdAndRecipient_Id(notificationId, account.id())
                .orElseThrow(NotificationService::forbidden);
        if (updated > 0 && current.getReadAt() != null) {
            publisher.publish(
                    account.id(), NotificationEvent.read(current.getId(), current.getReadAt()));
        }
        return NotificationResponseMapper.toResponse(current);
    }

    @Transactional
    public BulkReadResponse markAllRead(Authentication authentication) {
        AuthenticatedAccount account = accounts.requireActive(authentication);
        Instant now = Instant.now();
        int updated = notifications.markAllUnreadRead(account.id(), now);
        if (updated > 0) {
            publisher.publish(account.id(), NotificationEvent.readAll(updated, now));
        }
        return new BulkReadResponse(updated);
    }

    private static void validatePaging(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_SIZE) {
            throw new ApiException(
                    ErrorCode.BAD_REQUEST,
                    "page must be zero or greater and size must be between 1 and " + MAX_SIZE);
        }
        if ((long) page * size > Integer.MAX_VALUE) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "Notification page offset is too large");
        }
    }

    private static ApiException forbidden() {
        return new ApiException(ErrorCode.FORBIDDEN, ErrorCode.FORBIDDEN.defaultMessage());
    }

    /** Keeps PageRequest construction localized to one validated call. */
    private record PageableFactory(int page, int size) {
        org.springframework.data.domain.Pageable pageable() {
            return PageRequest.of(page, size, ORDER);
        }
    }
}
