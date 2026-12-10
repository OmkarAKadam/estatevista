package com.estatevista.email;

import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import com.estatevista.admin.service.AccountActionTokenService.IssuedToken;
import com.estatevista.audit.AuditEventService;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.user.entity.User;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class TransactionalEmailService {
    private static final Logger log = LoggerFactory.getLogger(TransactionalEmailService.class);
    private final BrevoProperties properties;
    private final BrevoEmailClient client;
    private final AuditEventService audit;
    private final boolean production;
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(32), Thread.ofPlatform().daemon().name("estatevista-email-", 0).factory());

    public TransactionalEmailService(BrevoProperties properties, BrevoEmailClient client,
            AuditEventService audit, Environment environment) {
        this.properties = properties;
        this.client = client;
        this.audit = audit;
        this.production = environment.matchesProfiles("prod");
    }

    public boolean enabled() { return properties.enabled(); }

    public boolean allowManualActivation() { return !production && !enabled(); }

    public void requireInvitationChannel() {
        if (!allowManualActivation()) requireEnabled();
    }

    public String deliverInvitation(User user, IssuedToken token) {
        if (allowManualActivation()) return token.rawToken();
        var action = "AGENT".equals(user.getRole().getName())
                ? EmailTemplates.Action.AGENT_INVITATION : EmailTemplates.Action.ADMIN_INVITATION;
        audit.recordAccountEmailQueuedInTransaction(user.getId());
        sendAfterCommit(user, action, token);
        return null;
    }

    public void requireEnabled() {
        if (!enabled()) throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "Email is currently unavailable.");
    }

    public void request(Runnable operation) {
        requireEnabled();
        if (!enqueue(operation)) throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "Email is currently unavailable.");
    }

    public void sendAfterCommit(User user, EmailTemplates.Action action, IssuedToken token) {
        UUID id = user.getId();
        String address = user.getEmail();
        String name = user.getFirstName();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                enqueue(() -> {
                    var result = client.send(address, null,
                            EmailTemplates.action(action, name, properties.publicOrigin(), token.rawToken()));
                    audit.recordAccountEmailOutcome(id, result);
                    if (result != BrevoEmailClient.Outcome.ACCEPTED) {
                        log.warn("Account email request ended with outcome={}", result);
                    }
                });
            }
        });
    }

    public BrevoEmailClient.Outcome contact(String name, String address, String topic, String message) {
        requireEnabled();
        var result = client.send(properties.contactRecipient(), address, EmailTemplates.contact(name, address, topic, message));
        if (result != BrevoEmailClient.Outcome.ACCEPTED) log.warn("Contact email outcome={}", result);
        return result;
    }

    private boolean enqueue(Runnable operation) {
        try {
            worker.execute(() -> {
                try {
                    operation.run();
                } catch (RuntimeException exception) {
                    log.warn("Email operation failed ({})", exception.getClass().getSimpleName());
                }
            });
            return true;
        } catch (RejectedExecutionException exception) {
            log.warn("Email queue unavailable");
            return false;
        }
    }

    @PreDestroy
    void stop() {
        worker.shutdown();
        try {
            if (!worker.awaitTermination(10, TimeUnit.SECONDS)) worker.shutdownNow();
        } catch (InterruptedException exception) {
            worker.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
