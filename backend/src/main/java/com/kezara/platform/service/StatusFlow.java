package com.kezara.platform.service;

import com.kezara.platform.domain.Enums.LeadStatus;
import com.kezara.platform.domain.Enums.RequestStatus;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** The allowed status transitions. Anything not listed here is rejected with 409. */
public final class StatusFlow {
    private StatusFlow() {}

    private static final Map<LeadStatus, Set<LeadStatus>> LEAD = new EnumMap<>(LeadStatus.class);
    private static final Map<RequestStatus, Set<RequestStatus>> REQUEST = new EnumMap<>(RequestStatus.class);

    static {
        LEAD.put(LeadStatus.NEW, EnumSet.of(LeadStatus.CONTACTED, LeadStatus.LOST));
        LEAD.put(LeadStatus.CONTACTED, EnumSet.of(LeadStatus.SITE_VISIT, LeadStatus.QUOTED, LeadStatus.LOST));
        LEAD.put(LeadStatus.SITE_VISIT, EnumSet.of(LeadStatus.QUOTED, LeadStatus.LOST));
        LEAD.put(LeadStatus.QUOTED, EnumSet.of(LeadStatus.WON, LeadStatus.LOST));
        LEAD.put(LeadStatus.WON, EnumSet.noneOf(LeadStatus.class));
        LEAD.put(LeadStatus.LOST, EnumSet.of(LeadStatus.CONTACTED)); // reopen

        REQUEST.put(RequestStatus.RECEIVED, EnumSet.of(RequestStatus.TRIAGED, RequestStatus.CANCELLED));
        REQUEST.put(RequestStatus.TRIAGED, EnumSet.of(RequestStatus.ASSIGNED, RequestStatus.CANCELLED));
        REQUEST.put(RequestStatus.ASSIGNED, EnumSet.of(RequestStatus.IN_PROGRESS, RequestStatus.CANCELLED));
        REQUEST.put(RequestStatus.IN_PROGRESS, EnumSet.of(RequestStatus.COMPLETED, RequestStatus.CANCELLED));
        REQUEST.put(RequestStatus.COMPLETED, EnumSet.of(RequestStatus.CLOSED));
        REQUEST.put(RequestStatus.CANCELLED, EnumSet.noneOf(RequestStatus.class));

        // Phase 2: tenant -> landlord -> company workflow (section 3A)
        REQUEST.put(RequestStatus.PENDING_LANDLORD, EnumSet.of(
                RequestStatus.APPROVED, RequestStatus.DECLINED, RequestStatus.COMPANY_REVIEW, RequestStatus.CANCELLED));
        REQUEST.put(RequestStatus.APPROVED, EnumSet.of(
                RequestStatus.COMPANY_REVIEW, RequestStatus.QUOTED, RequestStatus.SCHEDULED, RequestStatus.CANCELLED));
        REQUEST.put(RequestStatus.DECLINED, EnumSet.of(RequestStatus.COMPANY_REVIEW, RequestStatus.CANCELLED));
        REQUEST.put(RequestStatus.COMPANY_REVIEW, EnumSet.of(
                RequestStatus.QUOTED, RequestStatus.SCHEDULED, RequestStatus.IN_PROGRESS, RequestStatus.CANCELLED));
        REQUEST.put(RequestStatus.QUOTED, EnumSet.of(
                RequestStatus.APPROVED, RequestStatus.SCHEDULED, RequestStatus.DECLINED, RequestStatus.CANCELLED));
        REQUEST.put(RequestStatus.SCHEDULED, EnumSet.of(RequestStatus.IN_PROGRESS, RequestStatus.CANCELLED));
        REQUEST.put(RequestStatus.CLOSED, EnumSet.noneOf(RequestStatus.class));
    }

    public static Set<LeadStatus> leadNext(LeadStatus from) {
        return Collections.unmodifiableSet(LEAD.get(from));
    }

    public static Set<RequestStatus> requestNext(RequestStatus from) {
        return Collections.unmodifiableSet(REQUEST.get(from));
    }

    public static boolean isOpen(RequestStatus s) {
        return s != RequestStatus.COMPLETED && s != RequestStatus.CANCELLED && s != RequestStatus.CLOSED;
    }
}
