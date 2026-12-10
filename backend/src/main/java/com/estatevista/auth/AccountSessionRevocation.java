package com.estatevista.auth;

import java.util.List;
import java.util.UUID;

import com.estatevista.websocket.WebSocketSessionRevocationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
public class AccountSessionRevocation {
    private static final Logger log = LoggerFactory.getLogger(AccountSessionRevocation.class);
    private final JdbcTemplate jdbc;
    private final ObjectProvider<WebSocketSessionRevocationService> sockets;

    public AccountSessionRevocation(JdbcTemplate jdbc, ObjectProvider<WebSocketSessionRevocationService> sockets) {
        this.jdbc = jdbc;
        this.sockets = sockets;
    }

    /** Delete authoritative sessions with the account change, then close transports. */
    public void revoke(UUID userId) {
        List<String> revoked = jdbc.queryForList(
                "delete from spring_session where principal_name = ? returning session_id", String.class, userId.toString());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try {
                    var service = sockets.getIfAvailable();
                    if (service != null) {
                        for (String id : revoked) {
                            service.closeSocketsForSession(id, WebSocketSessionRevocationService.REASON_ACCOUNT_REVOKED);
                        }
                    }
                } catch (RuntimeException exception) {
                    log.warn("Account sockets could not be closed after lifecycle commit: {}", exception.getClass().getSimpleName());
                }
            }
        });
    }
}
