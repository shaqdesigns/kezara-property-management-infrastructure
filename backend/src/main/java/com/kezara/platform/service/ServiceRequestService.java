package com.kezara.platform.service;

import com.kezara.platform.domain.*;
import com.kezara.platform.domain.Enums.*;
import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.repo.*;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.util.PhoneNormalizer;
import com.kezara.platform.util.Text;
import com.kezara.platform.web.ApiException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class ServiceRequestService {

    private static final String THANKS = "Request received. Keep your reference number to track it.";

    private final ServiceRequestRepository requests;
    private final UserRepository users;
    private final VendorRepository vendors;
    private final ApprovalRuleRepository approvalRules;
    private final HistoryService history;
    private final ReferenceGenerator references;
    private final NotificationService notifier;

    public ServiceRequestService(ServiceRequestRepository requests, UserRepository users,
                                 VendorRepository vendors, ApprovalRuleRepository approvalRules,
                                 HistoryService history, ReferenceGenerator references,
                                 NotificationService notifier) {
        this.requests = requests;
        this.users = users;
        this.vendors = vendors;
        this.approvalRules = approvalRules;
        this.history = history;
        this.references = references;
        this.notifier = notifier;
    }

    // ------------------------------------------------------------------ public

    @Transactional
    public Receipt create(RequestCreate in) {
        if (Text.clean(in.website()) != null) { // honeypot
            return new Receipt("SR-RECEIVED", THANKS);
        }
        String phone = PhoneNormalizer.normalize(in.phone());
        if (phone == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a valid Kenyan phone number");
        }

        ServiceRequest r = new ServiceRequest();
        r.setReference(references.next("SR", requests::existsByReference));
        r.setRequesterName(in.requesterName().trim());
        r.setPhone(phone);
        String email = Text.clean(in.email());
        r.setEmail(email == null ? null : email.toLowerCase());
        r.setRequesterRole(in.requesterRole());
        r.setPropertyName(in.propertyName().trim());
        r.setUnitNumber(Text.clean(in.unitNumber()));
        r.setLocation(in.location().trim());
        r.setCategory(in.category());
        r.setSubType(Text.clean(in.subType()));
        r.setUrgency(in.urgency());
        r.setDescription(in.description().trim());
        r.setConsentGiven(true);
        r.setConsentAt(Instant.now());
        requests.save(r);

        history.record(EntityType.SERVICE_REQUEST, r.getId(), null, RequestStatus.RECEIVED.name(), null,
                "Submitted via website");
        notifier.requestReceived(r);
        return new Receipt(r.getReference(), THANKS);
    }

    /** Public tracking. Needs the reference AND the phone used to submit it; any mismatch is a plain 404. */
    @Transactional(readOnly = true)
    public TrackResult track(String reference, String phone) {
        String normalized = PhoneNormalizer.normalize(phone);
        String ref = Text.clean(reference);
        if (normalized == null || ref == null) {
            throw notFound();
        }
        return requests.findByReference(ref.toUpperCase())
                .filter(r -> r.getPhone().equals(normalized))
                .map(TrackResult::from)
                .orElseThrow(ServiceRequestService::notFound);
    }

    // ------------------------------------------------------------------ admin

    @Transactional(readOnly = true)
    public PageOf<RequestView> search(RequestStatus status, Urgency urgency, RequestCategory category,
                                      String q, int page, int size) {
        Specification<ServiceRequest> spec = (root, query, cb) -> cb.conjunction();
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (urgency != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("urgency"), urgency));
        }
        if (category != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("category"), category));
        }
        String text = Text.clean(q);
        if (text != null) {
            String like = "%" + Text.escapeLike(text.toLowerCase()) + "%";
            String phone = Text.phoneFragment(text);
            spec = spec.and((root, query, cb) -> {
                var byName = cb.like(cb.lower(root.get("requesterName")), like, '\\');
                var byRef = cb.like(cb.lower(root.get("reference")), like, '\\');
                var byProperty = cb.like(cb.lower(root.get("propertyName")), like, '\\');
                if (phone == null) {
                    return cb.or(byName, byRef, byProperty);
                }
                var byPhone = cb.like(root.get("phone"), "%" + Text.escapeLike(phone) + "%", '\\');
                return cb.or(byName, byRef, byProperty, byPhone);
            });
        }
        var result = requests.findAll(spec, PageRequest.of(Math.max(page, 0), LeadService.clampSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageOf.of(result, RequestView::from);
    }

    @Transactional(readOnly = true)
    public RequestDetail detail(Long id) {
        ServiceRequest r = find(id);
        return new RequestDetail(RequestView.from(r), history.list(EntityType.SERVICE_REQUEST, id),
                List.copyOf(StatusFlow.requestNext(r.getStatus())));
    }

    @Transactional
    public RequestView updateStatus(Long id, RequestStatusUpdate in, AuthUser actor) {
        ServiceRequest r = find(id);
        if (!StatusFlow.requestNext(r.getStatus()).contains(in.status())) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "A request cannot move from " + r.getStatus() + " to " + in.status());
        }
        RequestStatus from = r.getStatus();
        r.setStatus(in.status());
        if (in.status() == RequestStatus.COMPLETED) {
            r.setCompletedAt(Instant.now());
        }
        history.record(EntityType.SERVICE_REQUEST, r.getId(), from.name(), in.status().name(), actor.id(),
                Text.clean(in.note()));
        return RequestView.from(r);
    }

    /** Assigning moves RECEIVED/TRIAGED requests to ASSIGNED; closed requests cannot be reassigned. */
    @Transactional
    public RequestView assign(Long id, AssignRequest in, AuthUser actor) {
        ServiceRequest r = find(id);
        if (!StatusFlow.isOpen(r.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "A closed request cannot be reassigned");
        }
        User target = null;
        if (in.userId() != null) {
            target = users.findById(in.userId())
                    .filter(User::isActive)
                    .filter(u -> u.getRole() == Role.ADMIN || u.getRole() == Role.STAFF)
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Choose an active staff member"));
        }
        RequestStatus from = r.getStatus();
        r.setAssignedTo(target);
        if (target != null && (from == RequestStatus.RECEIVED || from == RequestStatus.TRIAGED)) {
            r.setStatus(RequestStatus.ASSIGNED);
        }
        history.record(EntityType.SERVICE_REQUEST, r.getId(), from.name(), r.getStatus().name(), actor.id(),
                target == null ? "Unassigned" : "Assigned to " + target.getFullName());
        return RequestView.from(r);
    }

    @Transactional
    public RequestView quote(Long id, QuoteRequest in, AuthUser actor) {
        ServiceRequest r = find(id);
        RequestStatus from = r.getStatus();
        if (from != RequestStatus.COMPANY_REVIEW && from != RequestStatus.APPROVED && from != RequestStatus.DECLINED) {
            throw new ApiException(HttpStatus.CONFLICT, "Cannot quote request in status " + from);
        }
        r.setQuotedAmount(in.quotedAmount());
        if (in.costBearer() != null) {
            r.setCostBearer(in.costBearer());
        }

        boolean autoApproved = false;
        if (r.getUnit() != null) {
            ApprovalRule rule = approvalRules.findByPropertyId(r.getUnit().getProperty().getId()).orElse(null);
            if (rule != null && rule.getAutoApproveLimit() != null
                    && in.quotedAmount().compareTo(rule.getAutoApproveLimit()) <= 0) {
                autoApproved = true;
            }
        }
        RequestStatus to = autoApproved ? RequestStatus.APPROVED : RequestStatus.QUOTED;
        r.setStatus(to);
        requests.save(r);

        String note = "Quoted KES " + in.quotedAmount()
                + (autoApproved ? " (auto-approved under property limit)" : "")
                + (Text.clean(in.note()) != null ? " - " + Text.clean(in.note()) : "");
        history.record(EntityType.SERVICE_REQUEST, r.getId(), from.name(), to.name(), actor.id(), note);
        notifier.requestStatusChanged(r, from, to);
        return RequestView.from(r);
    }

    @Transactional
    public RequestView schedule(Long id, ScheduleRequest in, AuthUser actor) {
        ServiceRequest r = find(id);
        RequestStatus from = r.getStatus();
        if (from != RequestStatus.COMPANY_REVIEW && from != RequestStatus.APPROVED
                && from != RequestStatus.QUOTED && from != RequestStatus.ASSIGNED) {
            throw new ApiException(HttpStatus.CONFLICT, "Cannot schedule request in status " + from);
        }
        Vendor vendor = null;
        if (in.vendorId() != null) {
            vendor = vendors.findById(in.vendorId()).filter(Vendor::isActive)
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Choose an active vendor/technician"));
            if (r.getCategory() != null && vendor.getTrade() != r.getCategory()) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Selected vendor does not match request category " + r.getCategory());
            }
        }
        r.setVendor(vendor);
        r.setScheduledAt(in.scheduledAt());
        r.setStatus(RequestStatus.SCHEDULED);
        requests.save(r);

        String note = "Scheduled for " + in.scheduledAt()
                + (vendor != null ? " with " + vendor.getFullName() : "")
                + (Text.clean(in.note()) != null ? " - " + Text.clean(in.note()) : "");
        history.record(EntityType.SERVICE_REQUEST, r.getId(), from.name(), RequestStatus.SCHEDULED.name(),
                actor.id(), note);
        notifier.requestStatusChanged(r, from, RequestStatus.SCHEDULED);
        return RequestView.from(r);
    }

    @Transactional
    public RequestView complete(Long id, CompleteRequest in, AuthUser actor) {
        ServiceRequest r = find(id);
        RequestStatus from = r.getStatus();
        if (from != RequestStatus.SCHEDULED && from != RequestStatus.IN_PROGRESS && from != RequestStatus.ASSIGNED) {
            throw new ApiException(HttpStatus.CONFLICT, "Cannot complete request in status " + from);
        }
        if (in.finalCost() != null) {
            r.setFinalCost(in.finalCost());
        }
        r.setCompletionNotes(Text.clean(in.completionNotes()));
        r.setCompletedAt(Instant.now());
        r.setStatus(RequestStatus.COMPLETED);
        requests.save(r);

        history.record(EntityType.SERVICE_REQUEST, r.getId(), from.name(), RequestStatus.COMPLETED.name(),
                actor.id(), Text.clean(in.completionNotes()));
        notifier.requestStatusChanged(r, from, RequestStatus.COMPLETED);
        return RequestView.from(r);
    }

    /** Sends an approval reminder to the property's landlord (called manually by admin). */
    @Transactional
    public RequestView remindLandlord(Long id, AuthUser actor) {
        ServiceRequest r = find(id);
        if (r.getStatus() != RequestStatus.PENDING_LANDLORD) {
            throw new ApiException(HttpStatus.CONFLICT, "Only requests pending landlord approval can be reminded");
        }
        sendLandlordReminder(r, actor.id(), "Sent landlord approval reminder notification");
        return RequestView.from(r);
    }

    /** Automatically notifies landlords when a PENDING_LANDLORD request exceeds 48 hours without approval. */
    @Scheduled(fixedDelayString = "${kezara.requests.escalation-check-ms:3600000}")
    @Transactional
    public int processOverdueLandlordApprovals() {
        Instant cutoff = Instant.now().minus(Duration.ofHours(48));
        List<ServiceRequest> overdue = requests
                .findByStatusAndCreatedAtBeforeAndEscalatedAtIsNull(RequestStatus.PENDING_LANDLORD, cutoff);
        for (ServiceRequest r : overdue) {
            r.setEscalatedAt(Instant.now());
            sendLandlordReminder(r, null, "Auto-notified landlord after 48h awaiting approval");
        }
        return overdue.size();
    }

    private void sendLandlordReminder(ServiceRequest r, Long actorId, String note) {
        User landlord = (r.getUnit() != null && r.getUnit().getProperty() != null
                && r.getUnit().getProperty().getClient() != null)
                ? r.getUnit().getProperty().getClient().getUser()
                : null;
        Instant now = Instant.now();
        r.setReminderSentAt(now);
        if (r.getEscalatedAt() == null && r.getCreatedAt() != null
                && r.getCreatedAt().isBefore(now.minus(Duration.ofHours(48)))) {
            r.setEscalatedAt(now);
        }
        requests.save(r);
        notifier.landlordApprovalReminder(r, landlord);
        history.record(EntityType.SERVICE_REQUEST, r.getId(),
                RequestStatus.PENDING_LANDLORD.name(), RequestStatus.PENDING_LANDLORD.name(),
                actorId, note);
    }

    private ServiceRequest find(Long id) {
        return requests.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Service request not found"));
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "No request found with that reference and phone number");
    }
}
