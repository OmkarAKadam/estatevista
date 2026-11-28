package com.estatevista.dashboard.repository;

import com.estatevista.user.entity.AccountStatus;

/** Grouped account status count used by the administrator dashboard. */
public interface AccountStatusCountProjection {
    AccountStatus getStatus();

    long getCount();
}
