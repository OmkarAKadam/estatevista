package com.estatevista.dashboard.repository;

import com.estatevista.user.entity.AccountStatus;

/** Grouped role/status count used by the administrator dashboard. */
public interface RoleStatusCountProjection {
    String getRole();

    AccountStatus getStatus();

    long getCount();
}
