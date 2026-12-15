package com.kezara.platform.service;

import com.kezara.platform.domain.CleaningBooking;
import com.kezara.platform.domain.Enums.RequestStatus;
import com.kezara.platform.domain.Enums.TokenPurpose;
import com.kezara.platform.domain.Enums.Urgency;
import com.kezara.platform.domain.Lead;
import com.kezara.platform.domain.ServiceRequest;
import com.kezara.platform.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Logs references only. Never log names, phone numbers or message text (personal data). */
@Service
public class LoggingNotificationService implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(LoggingNotificationService.class);

    @Override
    public void leadReceived(Lead lead) {
        log.info("New quote request {} ({})", lead.getReference(), lead.getDivision());
    }

    @Override
    public void requestReceived(ServiceRequest request) {
        if (request.getUrgency() == Urgency.EMERGENCY) {
            log.warn("EMERGENCY service request {} ({})", request.getReference(), request.getCategory());
        } else {
            log.info("New service request {} ({}, {})", request.getReference(), request.getCategory(), request.getUrgency());
        }
    }

    @Override
    public void requestStatusChanged(ServiceRequest request, RequestStatus from, RequestStatus to) {
        log.info("Service request {} status changed: {} -> {}", request.getReference(), from, to);
    }

    @Override
    public void passwordTokenIssued(User user, TokenPurpose purpose, String rawToken) {
        // Security rule: never log raw tokens or personal emails/phones.
        log.info("Issued {} password token for user id={}", purpose, user.getId());
    }

    @Override
    public void cleaningPaymentPrompt(CleaningBooking booking) {
        log.info("Cleaning booking {} awaiting {} payment ({})",
                booking.getReference(), booking.getPaymentMethod(), booking.getQuotedPrice());
    }

    @Override
    public void landlordApprovalReminder(ServiceRequest request, User landlord) {
        log.info("Landlord approval reminder sent for request {} (landlordUserId={})",
                request.getReference(), landlord != null ? landlord.getId() : null);
    }
}
