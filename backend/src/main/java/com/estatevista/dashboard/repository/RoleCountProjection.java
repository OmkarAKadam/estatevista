package com.estatevista.dashboard.repository;

/** Grouped account role count used by the administrator dashboard. */
public interface RoleCountProjection {
    String getRole();

    long getCount();
}
