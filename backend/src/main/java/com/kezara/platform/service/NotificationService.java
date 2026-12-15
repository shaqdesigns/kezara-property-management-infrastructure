package com.kezara.platform.service;

import com.kezara.platform.domain.CleaningBooking;
import com.kezara.platform.domain.Enums.RequestStatus;
import com.kezara.platform.domain.Enums.TokenPurpose;
import com.kezara.platform.domain.Lead;
import com.kezara.platform.domain.ServiceRequest;
import com.kezara.platform.domain.User;

/**
 * Seam for staff and customer notifications. The MVP only logs; replace the implementation with email
 * and/or WhatsApp Business API calls (see docs/IMPLEMENTATION_GUIDE.md, step 8) without touching callers.
 */
public interface NotificationService {
    void leadReceived(Lead lead);

    void requestReceived(ServiceRequest request);

    void requestStatusChanged(ServiceRequest request, RequestStatus from, RequestStatus to);

    void passwordTokenIssued(User user, TokenPurpose purpose, String rawToken);

    void cleaningPaymentPrompt(CleaningBooking booking);

    void landlordApprovalReminder(ServiceRequest request, User landlord);
}
