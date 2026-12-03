package com.estatevista.dashboard.repository;

/** Grouped inquiry status count used by dashboard aggregation. */
public interface StatusCountProjection {
    String getStatus();

    long getCount();
}
