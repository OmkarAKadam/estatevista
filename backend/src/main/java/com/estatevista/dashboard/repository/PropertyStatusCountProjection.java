package com.estatevista.dashboard.repository;

import com.estatevista.property.entity.PropertyStatus;

/** Grouped property status count used by dashboard aggregation. */
public interface PropertyStatusCountProjection {
    PropertyStatus getStatus();

    long getCount();
}
