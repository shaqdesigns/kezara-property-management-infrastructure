package com.kezara.platform.service;

import com.kezara.platform.domain.*;
import com.kezara.platform.domain.Enums.*;
import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.repo.*;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.util.PhoneNormalizer;
import com.kezara.platform.util.Text;
import com.kezara.platform.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class PortalService {

    private final PropertyRepository properties;
    private final PropertyUnitRepository units;
    private final TenancyRepository tenancies;
    private final UserRepository users;
    private final ServiceRequestRepository requests;
    private final ApprovalRuleRepository approvalRules;
    private final HistoryService history;
    private final ReferenceGenerator references;
    private final NotificationService notifier;
    private final PasswordEncoder encoder;
    private final PasswordTokenService tokenService;
    private final boolean returnInviteToken;

    public PortalService(PropertyRepository properties, PropertyUnitRepository units,
                         TenancyRepository tenancies, UserRepository users,
                         ServiceRequestRepository requests, ApprovalRuleRepository approvalRules,
                         HistoryService history, ReferenceGenerator references,
                         NotificationService notifier, PasswordEncoder encoder,
                         PasswordTokenService tokenService,
                         @Value("${kezara.dev.return-invite-token:false}") boolean returnInviteToken) {
        this.properties = properties;
        this.units = units;
        this.tenancies = tenancies;
        this.users = users;
        this.requests = requests;
        this.approvalRules = approvalRules;
        this.history = history;
        this.references = references;
        this.notifier = notifier;
        this.encoder = encoder;
        this.tokenService = tokenService;
        this.returnInviteToken = returnInviteToken;
    }

    // ------------------------------------------------------------------ /api/v1/me

    @Transactional(readOnly = true)
    public MeProfileView profile(AuthUser principal) {
        User u = users.findById(principal.id())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
        List<PropertyView> owned = principal.role() == Role.LANDLORD
                ? properties.findByClientUserIdOrderByNameAsc(principal.id()).stream().map(PropertyView::from).toList()
                : List.of();
        TenantUnitView unit = principal.role() == Role.TENANT
                ? findActiveTenantUnit(principal.id())
                : null;
        return new MeProfileView(UserView.from(u), owned, unit);
    }

    // ------------------------------------------------------------------ /api/v1/landlord

    @Transactional(readOnly = true)
    public List<PropertyView> landlordProperties(AuthUser landlord) {
        return properties.findByClientUserIdOrderByNameAsc(landlord.id()).stream()
                .map(PropertyView::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UnitView> landlordPropertyUnits(AuthUser landlord, Long propertyId) {
        Property p = properties.findByIdAndClientUserId(propertyId, landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Property not found"));
        List<Tenancy> propTenancies = tenancies.findByUnitPropertyIdOrderByStartDateDesc(p.getId());
        return units.findByPropertyIdOrderByUnitNumberAsc(p.getId()).stream().map(u -> {
            Tenancy active = propTenancies.stream()
                    .filter(t -> t.getUnit().getId().equals(u.getId()) && t.getStatus() == TenancyStatus.ACTIVE)
                    .findFirst().orElse(null);
            return new UnitView(u.getId(), p.getId(), p.getName(), u.getUnitNumber(),
                    u.getFloorLabel(), u.getUnitType(), u.getMonthlyRent(), u.isActive(), u.isListedForRent(),
                    active == null ? null : active.getTenant().getFullName(),
                    active == null ? null : active.getId());
        }).toList();
    }

    @Transactional
    public PropertyView confirmPropertyListing(AuthUser landlord, Long propertyId, boolean confirmed) {
        Property p = properties.findByIdAndClientUserId(propertyId, landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Property not found"));
        p.setListingConfirmed(confirmed);
        if (confirmed) {
            p.setListingConfirmedAt(Instant.now());
            p.setListingConfirmedBy(users.findById(landlord.id()).orElse(null));
        } else {
            p.setListingConfirmedAt(null);
            p.setListingConfirmedBy(null);
        }
        return PropertyView.from(properties.save(p));
    }

    @Transactional(readOnly = true)
    public List<TenancyView> landlordTenants(AuthUser landlord) {
        return tenancies.findByUnitPropertyClientUserIdOrderByStartDateDesc(landlord.id()).stream()
                .map(t -> toTenancyView(t, null))
                .toList();
    }

    @Transactional
    public TenancyView createTenantAsLandlord(AuthUser landlord, TenancyCreate in) {
        PropertyUnit unit = units.findByIdAndPropertyClientUserId(in.unitId(), landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Unit not found"));
        return createTenancyForUnit(unit, in, landlord.id());
    }

    @Transactional
    public TenancyView resendInviteAsLandlord(AuthUser landlord, Long tenancyId) {
        Tenancy t = tenancies.findByIdAndUnitPropertyClientUserId(tenancyId, landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tenancy not found"));
        if (t.getStatus() != TenancyStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "Cannot invite a tenant on an ended tenancy");
        }
        User creator = users.findById(landlord.id()).orElse(null);
        String raw = tokenService.issue(t.getTenant(), TokenPurpose.INVITE, creator);
        return toTenancyView(t, returnInviteToken ? raw : null);
    }

    @Transactional
    public TenancyView endTenancyAsLandlord(AuthUser landlord, Long tenancyId) {
        Tenancy t = tenancies.findByIdAndUnitPropertyClientUserId(tenancyId, landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tenancy not found"));
        return endTenancy(t);
    }

    @Transactional(readOnly = true)
    public List<RequestView> landlordRequests(AuthUser landlord, RequestStatus status) {
        List<ServiceRequest> list = status == null
                ? requests.findByUnitPropertyClientUserIdOrderByCreatedAtDesc(landlord.id())
                : requests.findByStatusAndUnitPropertyClientUserIdOrderByCreatedAtDesc(status, landlord.id());
        return list.stream().map(RequestView::from).toList();
    }

    @Transactional
    public RequestView approveRequest(AuthUser landlord, Long requestId, LandlordApproveRequest in) {
        ServiceRequest r = requests.findByIdAndUnitPropertyClientUserId(requestId, landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Service request not found"));
        RequestStatus from = r.getStatus();
        if (from != RequestStatus.PENDING_LANDLORD && from != RequestStatus.QUOTED) {
            throw new ApiException(HttpStatus.CONFLICT, "Request cannot be approved from status " + from);
        }
        User actor = users.findById(landlord.id()).orElse(null);
        r.setApprovedBy(actor);
        r.setApprovedAt(Instant.now());
        if (in.approvalLimit() != null) {
            r.setApprovalLimit(in.approvalLimit());
        }
        r.setCostBearer(in.costBearer() != null ? in.costBearer() : CostBearer.LANDLORD);

        RequestStatus to = from == RequestStatus.PENDING_LANDLORD
                ? RequestStatus.COMPANY_REVIEW
                : RequestStatus.APPROVED;
        r.setStatus(to);
        requests.save(r);

        if (from == RequestStatus.PENDING_LANDLORD) {
            history.record(EntityType.SERVICE_REQUEST, r.getId(), from.name(), RequestStatus.APPROVED.name(),
                    landlord.id(), Text.clean(in.note()));
            history.record(EntityType.SERVICE_REQUEST, r.getId(), RequestStatus.APPROVED.name(),
                    RequestStatus.COMPANY_REVIEW.name(), null, "Queued for company review");
        } else {
            history.record(EntityType.SERVICE_REQUEST, r.getId(), from.name(), RequestStatus.APPROVED.name(),
                    landlord.id(), Text.clean(in.note()));
        }
        notifier.requestStatusChanged(r, from, to);
        return RequestView.from(r);
    }

    @Transactional
    public RequestView declineRequest(AuthUser landlord, Long requestId, LandlordDeclineRequest in) {
        ServiceRequest r = requests.findByIdAndUnitPropertyClientUserId(requestId, landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Service request not found"));
        RequestStatus from = r.getStatus();
        if (from != RequestStatus.PENDING_LANDLORD && from != RequestStatus.QUOTED) {
            throw new ApiException(HttpStatus.CONFLICT, "Request cannot be declined from status " + from);
        }
        r.setStatus(RequestStatus.DECLINED);
        r.setDeclineReason(in.reason().trim());
        requests.save(r);
        history.record(EntityType.SERVICE_REQUEST, r.getId(), from.name(), RequestStatus.DECLINED.name(),
                landlord.id(), in.reason().trim());
        notifier.requestStatusChanged(r, from, RequestStatus.DECLINED);
        return RequestView.from(r);
    }

    @Transactional(readOnly = true)
    public ApprovalRuleView getApprovalRule(AuthUser landlord, Long propertyId) {
        Property p = properties.findByIdAndClientUserId(propertyId, landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Property not found"));
        return ApprovalRuleView.from(p, approvalRules.findByPropertyId(p.getId()).orElse(null));
    }

    @Transactional
    public ApprovalRuleView updateApprovalRule(AuthUser landlord, Long propertyId, ApprovalRuleUpdate in) {
        Property p = properties.findByIdAndClientUserId(propertyId, landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Property not found"));
        ApprovalRule rule = approvalRules.findByPropertyId(p.getId()).orElseGet(() -> {
            ApprovalRule created = new ApprovalRule();
            created.setProperty(p);
            return created;
        });
        rule.setAutoApproveLimit(in.autoApproveLimit());
        rule.setEmergencyPreapproved(in.emergencyPreapproved());
        if (in.cleaningPayer() != null) {
            rule.setCleaningPayer(in.cleaningPayer());
        }
        rule.setUpdatedBy(users.findById(landlord.id()).orElse(null));
        return ApprovalRuleView.from(p, approvalRules.save(rule));
    }

    // ------------------------------------------------------------------ admin tenancy helpers

    @Transactional
    public TenancyView createTenancyAsAdmin(TenancyCreate in, AuthUser actor) {
        PropertyUnit unit = units.findById(in.unitId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Unit not found"));
        return createTenancyForUnit(unit, in, actor.id());
    }

    @Transactional
    public TenancyView endTenancyAsAdmin(Long tenancyId) {
        Tenancy t = tenancies.findById(tenancyId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tenancy not found"));
        return endTenancy(t);
    }

    @Transactional
    public TenancyView resendTenancyInviteAsAdmin(Long tenancyId, AuthUser actor) {
        Tenancy t = tenancies.findById(tenancyId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tenancy not found"));
        if (t.getStatus() != TenancyStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "Cannot invite a tenant on an ended tenancy");
        }
        User creator = users.findById(actor.id()).orElse(null);
        String raw = tokenService.issue(t.getTenant(), TokenPurpose.INVITE, creator);
        return toTenancyView(t, returnInviteToken ? raw : null);
    }

    // ------------------------------------------------------------------ /api/v1/tenant

    @Transactional(readOnly = true)
    public TenantUnitView tenantUnit(AuthUser tenant) {
        TenantUnitView view = findActiveTenantUnit(tenant.id());
        if (view == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No active unit found for this account");
        }
        return view;
    }

    @Transactional(readOnly = true)
    public List<RequestView> tenantRequests(AuthUser tenant) {
        return requests.findBySubmittedByIdOrderByCreatedAtDesc(tenant.id()).stream()
                .map(RequestView::from)
                .toList();
    }

    @Transactional
    public RequestView createTenantRequest(AuthUser tenant, TenantRequestCreate in) {
        Tenancy active = tenancies.findFirstByTenantIdAndStatusOrderByStartDateDesc(tenant.id(), TenancyStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "You do not have an active tenancy"));
        User user = users.findById(tenant.id())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
        PropertyUnit unit = active.getUnit();
        Property prop = unit.getProperty();

        ServiceRequest r = new ServiceRequest();
        r.setReference(references.next("SR", requests::existsByReference));
        r.setRequesterName(user.getFullName());
        r.setPhone(user.getPhone() != null ? user.getPhone() : "+254700000000");
        r.setEmail(user.getEmail());
        r.setRequesterRole(RequesterRole.TENANT);
        r.setPropertyName(prop.getName());
        r.setUnitNumber(unit.getUnitNumber());
        r.setLocation(prop.getAddress() + ", " + prop.getCounty());
        r.setCategory(in.category());
        r.setSubType(Text.clean(in.subType()));
        r.setUrgency(in.urgency());
        r.setDescription(in.description().trim());
        r.setUnit(unit);
        r.setSubmittedBy(user);
        r.setConsentGiven(true);
        r.setConsentAt(user.getPrivacyConsentAt() != null ? user.getPrivacyConsentAt() : Instant.now());

        ApprovalRule rule = approvalRules.findByPropertyId(prop.getId()).orElse(null);
        boolean emergencySkip = in.urgency() == Urgency.EMERGENCY && (rule == null || rule.isEmergencyPreapproved());
        RequestStatus initialStatus = emergencySkip ? RequestStatus.COMPANY_REVIEW : RequestStatus.PENDING_LANDLORD;
        r.setStatus(initialStatus);
        requests.save(r);

        String note = emergencySkip
                ? "Emergency request from tenant portal (unit " + unit.getUnitNumber() + "): pre-approved for company review"
                : "Submitted from tenant portal (unit " + unit.getUnitNumber() + "), awaiting landlord approval";
        history.record(EntityType.SERVICE_REQUEST, r.getId(), null, initialStatus.name(), user.getId(), note);
        notifier.requestReceived(r);
        return RequestView.from(r);
    }

    // ------------------------------------------------------------------ shared helpers

    private TenancyView createTenancyForUnit(PropertyUnit unit, TenancyCreate in, Long actorId) {
        if (tenancies.existsByUnitIdAndStatus(unit.getId(), TenancyStatus.ACTIVE)) {
            throw new ApiException(HttpStatus.CONFLICT, "This unit already has an active tenant");
        }
        String phone = PhoneNormalizer.normalize(in.phone());
        if (phone == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a valid Kenyan phone number");
        }
        String rawEmail = Text.clean(in.email());
        String loginEmail = rawEmail != null
                ? rawEmail.toLowerCase()
                : phone.replace("+", "") + "@tenant.kezara.local";

        if (users.existsByEmailIgnoreCase(loginEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "A user with that email already exists");
        }

        User creator = users.findById(actorId).orElse(null);
        User tenantUser = new User();
        tenantUser.setFullName(in.fullName().trim());
        tenantUser.setEmail(loginEmail);
        tenantUser.setPhone(phone);
        tenantUser.setRole(Role.TENANT);
        tenantUser.setPasswordHash(encoder.encode(UUID.randomUUID().toString()));
        tenantUser.setCreatedBy(creator);
        tenantUser = users.save(tenantUser);

        Tenancy tenancy = new Tenancy();
        tenancy.setUnit(unit);
        tenancy.setTenant(tenantUser);
        tenancy.setStartDate(in.startDate());
        tenancy.setStatus(TenancyStatus.ACTIVE);
        tenancy.setCreatedBy(creator);
        tenancy = tenancies.save(tenancy);

        // Automatically disable unit from house hunting once occupied
        if (unit.isListedForRent()) {
            unit.setListedForRent(false);
            units.save(unit);
        }

        String rawToken = tokenService.issue(tenantUser, TokenPurpose.INVITE, creator);
        return toTenancyView(tenancy, returnInviteToken ? rawToken : null);
    }

    private TenancyView endTenancy(Tenancy t) {
        if (t.getStatus() == TenancyStatus.ENDED) {
            return toTenancyView(t, null);
        }
        t.setStatus(TenancyStatus.ENDED);
        t.setEndDate(LocalDate.now());
        t = tenancies.save(t);

        User tenant = t.getTenant();
        if (!tenancies.existsByTenantIdAndStatus(tenant.getId(), TenancyStatus.ACTIVE)) {
            tenant.setActive(false);
            users.save(tenant);
        }
        return toTenancyView(t, null);
    }

    private TenantUnitView findActiveTenantUnit(Long tenantId) {
        return tenancies.findFirstByTenantIdAndStatusOrderByStartDateDesc(tenantId, TenancyStatus.ACTIVE)
                .map(t -> {
                    PropertyUnit u = t.getUnit();
                    Property p = u.getProperty();
                    return new TenantUnitView(t.getId(), u.getId(), u.getUnitNumber(), u.getFloorLabel(),
                            u.getUnitType(), u.getMonthlyRent(), p.getId(), p.getName(), p.getAddress(),
                            p.getCounty(), p.getClient().getFullName(), t.getStartDate());
                })
                .orElse(null);
    }

    public static TenancyView toTenancyView(Tenancy t, String inviteToken) {
        PropertyUnit u = t.getUnit();
        Property p = u.getProperty();
        User tenant = t.getTenant();
        return new TenancyView(t.getId(), u.getId(), u.getUnitNumber(), p.getId(), p.getName(),
                tenant.getId(), tenant.getFullName(), tenant.getEmail(), tenant.getPhone(),
                tenant.isActive(), tenant.getPrivacyConsentAt() != null,
                t.getStartDate(), t.getEndDate(), t.getStatus(), inviteToken);
    }
}
