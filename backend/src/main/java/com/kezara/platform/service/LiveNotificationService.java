package com.kezara.platform.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kezara.platform.domain.CleaningBooking;
import com.kezara.platform.domain.Enums.RequestStatus;
import com.kezara.platform.domain.Enums.TokenPurpose;
import com.kezara.platform.domain.Enums.Urgency;
import com.kezara.platform.domain.Lead;
import com.kezara.platform.domain.ServiceRequest;
import com.kezara.platform.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Live transactional email (Brevo REST API) and WhatsApp Business Cloud API notifications.
 * Falls back gracefully to reference-only logging when API keys are not configured.
 * Never logs raw tokens, emails, or phone numbers.
 */
@Service
@Primary
public class LiveNotificationService implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(LiveNotificationService.class);

    private final LoggingNotificationService fallback;
    private final ObjectMapper json;
    private final HttpClient http;
    private final ExecutorService executor;

    private final String portalBaseUrl;
    private final String emailApiUrl;
    private final String emailApiKey;
    private final String emailFrom;
    private final String emailFromName;
    private final String staffAlertEmail;
    private final String whatsappApiUrl;
    private final String whatsappToken;
    private final String staffAlertWhatsapp;

    public LiveNotificationService(
            LoggingNotificationService fallback,
            ObjectMapper json,
            @Value("${kezara.notifications.portal-base-url:http://localhost:3000}") String portalBaseUrl,
            @Value("${kezara.notifications.email-api-url:https://api.brevo.com/v3/smtp/email}") String emailApiUrl,
            @Value("${kezara.notifications.email-api-key:}") String emailApiKey,
            @Value("${kezara.notifications.email-from:noreply@kezara.co.ke}") String emailFrom,
            @Value("${kezara.notifications.email-from-name:Kezara Property Group}") String emailFromName,
            @Value("${kezara.notifications.staff-alert-email:}") String staffAlertEmail,
            @Value("${kezara.notifications.whatsapp-api-url:}") String whatsappApiUrl,
            @Value("${kezara.notifications.whatsapp-token:}") String whatsappToken,
            @Value("${kezara.notifications.staff-alert-whatsapp:}") String staffAlertWhatsapp) {
        this.fallback = fallback;
        this.json = json;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "kezara-notifier");
            t.setDaemon(true);
            return t;
        });
        this.portalBaseUrl = portalBaseUrl.replaceAll("/+$", "");
        this.emailApiUrl = emailApiUrl;
        this.emailApiKey = emailApiKey;
        this.emailFrom = emailFrom;
        this.emailFromName = emailFromName;
        this.staffAlertEmail = staffAlertEmail;
        this.whatsappApiUrl = whatsappApiUrl;
        this.whatsappToken = whatsappToken;
        this.staffAlertWhatsapp = staffAlertWhatsapp;
        log.info("Notifications initialized: emailConfigured={}, whatsappConfigured={}, portalBaseUrl={}",
                !isBlank(this.emailApiKey), !isBlank(this.whatsappApiUrl) && !isBlank(this.whatsappToken),
                this.portalBaseUrl);
    }

    @Override
    public void leadReceived(Lead lead) {
        fallback.leadReceived(lead);
        if (!isBlank(staffAlertEmail)) {
            String subject = "New Quote Request: " + lead.getReference() + " (" + lead.getDivision() + ")";
            String body = "Reference: " + lead.getReference()
                    + "\nDivision: " + lead.getDivision()
                    + "\nLocation: " + lead.getLocation()
                    + "\nOpen in admin: " + portalBaseUrl + "/admin/leads";
            sendEmailAsync(staffAlertEmail, subject, body);
        }
    }

    @Override
    public void requestReceived(ServiceRequest request) {
        fallback.requestReceived(request);
        boolean emergency = request.getUrgency() == Urgency.EMERGENCY;
        if (!isBlank(staffAlertEmail)) {
            String prefix = emergency ? "[EMERGENCY] " : "";
            String subject = prefix + "Service Request: " + request.getReference() + " (" + request.getCategory() + ")";
            String body = "Reference: " + request.getReference()
                    + "\nProperty: " + request.getPropertyName()
                    + (request.getUnitNumber() != null ? " (Unit " + request.getUnitNumber() + ")" : "")
                    + "\nCategory: " + request.getCategory()
                    + "\nUrgency: " + request.getUrgency()
                    + "\nStatus: " + request.getStatus()
                    + "\nOpen in admin: " + portalBaseUrl + "/admin/requests";
            sendEmailAsync(staffAlertEmail, subject, body);
        }
        if (emergency && !isBlank(staffAlertWhatsapp)) {
            sendWhatsappAsync(staffAlertWhatsapp,
                    "EMERGENCY repair " + request.getReference() + " at " + request.getPropertyName()
                            + " (" + request.getCategory() + "). Check admin: " + portalBaseUrl + "/admin/requests");
        }
    }

    @Override
    public void requestStatusChanged(ServiceRequest request, RequestStatus from, RequestStatus to) {
        fallback.requestStatusChanged(request, from, to);
        if (!isBlank(request.getEmail()) && !request.getEmail().endsWith(".local")) {
            String subject = "Repair Update: " + request.getReference() + " is now " + to;
            String body = "Your repair request " + request.getReference() + " for " + request.getPropertyName()
                    + " has moved from " + from + " to " + to + "."
                    + (request.getScheduledAt() != null ? "\nScheduled: " + request.getScheduledAt() : "")
                    + (request.getDeclineReason() != null ? "\nReason: " + request.getDeclineReason() : "")
                    + "\nSign in: " + portalBaseUrl + "/portal/login";
            sendEmailAsync(request.getEmail(), subject, body);
        }
    }

    @Override
    public void passwordTokenIssued(User user, TokenPurpose purpose, String rawToken) {
        fallback.passwordTokenIssued(user, purpose, rawToken);
        String link = portalBaseUrl + "/portal/set-password?token=" + rawToken;
        if (!isBlank(user.getEmail()) && !user.getEmail().endsWith(".local")) {
            String subject = purpose == TokenPurpose.INVITE
                    ? "Set your Kezara Portal password"
                    : "Reset your Kezara Portal password";
            String body = "Hello " + user.getFullName() + ",\n\n"
                    + "Use this one-time link (valid for 72 hours) to set your password:\n"
                    + link + "\n\nIf you did not expect this message, you can ignore it.";
            sendEmailAsync(user.getEmail(), subject, body);
        }
        if (!isBlank(user.getPhone())) {
            String waText = "Hello " + user.getFullName() + ", set your Kezara Portal password (valid 72h): " + link;
            sendWhatsappAsync(user.getPhone(), waText);
        }
    }

    @Override
    public void cleaningPaymentPrompt(CleaningBooking booking) {
        fallback.cleaningPaymentPrompt(booking);
        User tenant = booking.getBookedBy();
        if (tenant != null && !isBlank(tenant.getEmail()) && !tenant.getEmail().endsWith(".local")) {
            String subject = "Complete payment for cleaning booking " + booking.getReference();
            String body = "Hello " + tenant.getFullName() + ",\n\n"
                    + "Please complete your " + booking.getPaymentMethod() + " payment of KES "
                    + booking.getQuotedPrice() + " for cleaning booking " + booking.getReference()
                    + " before a cleaner is assigned.";
            sendEmailAsync(tenant.getEmail(), subject, body);
        }
    }

    @Override
    public void landlordApprovalReminder(ServiceRequest request, User landlord) {
        fallback.landlordApprovalReminder(request, landlord);
        String portalLink = portalBaseUrl + "/portal/login";
        if (landlord != null) {
            if (!isBlank(landlord.getEmail()) && !landlord.getEmail().endsWith(".local")) {
                String subject = "Reminder: Repair request " + request.getReference() + " awaiting your approval";
                String body = "Hello " + landlord.getFullName() + ",\n\n"
                        + "Repair request " + request.getReference() + " for " + request.getPropertyName()
                        + (request.getUnitNumber() != null ? " (Unit " + request.getUnitNumber() + ")" : "")
                        + " has been awaiting your approval.\nPlease sign in to review: " + portalLink;
                sendEmailAsync(landlord.getEmail(), subject, body);
            }
            if (!isBlank(landlord.getPhone())) {
                sendWhatsappAsync(landlord.getPhone(),
                        "Reminder: Repair request " + request.getReference() + " at " + request.getPropertyName()
                                + " is awaiting your approval. Sign in: " + portalLink);
            }
        }
        if (!isBlank(staffAlertEmail)) {
            sendEmailAsync(staffAlertEmail,
                    "Landlord reminder sent: " + request.getReference(),
                    "A landlord approval reminder was sent for " + request.getReference()
                            + " (" + request.getPropertyName() + ").");
        }
    }

    private void sendEmailAsync(String to, String subject, String textContent) {
        if (isBlank(emailApiKey) || isBlank(emailApiUrl)) {
            return;
        }
        executor.submit(() -> {
            try {
                Map<String, Object> payload = Map.of(
                        "sender", Map.of("name", emailFromName, "email", emailFrom),
                        "to", List.of(Map.of("email", to)),
                        "subject", subject,
                        "textContent", textContent
                );
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(emailApiUrl))
                        .timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/json")
                        .header("api-key", emailApiKey)
                        .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)))
                        .build();
                HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() >= 400) {
                    log.warn("Email delivery returned HTTP {}: {}", res.statusCode(), res.body());
                } else {
                    log.info("Email delivery accepted (HTTP {})", res.statusCode());
                }
            } catch (Exception ex) {
                log.warn("Email delivery failed: {}", ex.getMessage());
            }
        });
    }

    private void sendWhatsappAsync(String rawPhone, String text) {
        if (isBlank(whatsappApiUrl) || isBlank(whatsappToken)) {
            return;
        }
        String digits = rawPhone.replaceAll("\\D", "");
        if (digits.isEmpty()) return;
        executor.submit(() -> {
            try {
                Map<String, Object> payload = Map.of(
                        "messaging_product", "whatsapp",
                        "to", digits,
                        "type", "text",
                        "text", Map.of("body", text)
                );
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(whatsappApiUrl))
                        .timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/json")
                        .header("Authorization", "Bearer " + whatsappToken)
                        .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)))
                        .build();
                HttpResponse<Void> res = http.send(req, HttpResponse.BodyHandlers.discarding());
                if (res.statusCode() >= 400) {
                    log.warn("WhatsApp delivery returned HTTP {}", res.statusCode());
                }
            } catch (Exception ex) {
                log.warn("WhatsApp delivery failed: {}", ex.getMessage());
            }
        });
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
