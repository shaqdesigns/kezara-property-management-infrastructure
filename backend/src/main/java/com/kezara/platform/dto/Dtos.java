package com.kezara.platform.dto;

import com.kezara.platform.domain.*;
import com.kezara.platform.domain.Enums.*;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.Page;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Request and response bodies for the REST API. */
public final class Dtos {
    private Dtos() {}

    /** Kenyan mobile: 07XXXXXXXX, 01XXXXXXXX, 2547XXXXXXXX or +2547XXXXXXXX; spaces and hyphens allowed. */
    public static final String KE_PHONE = "^(?:\\+?254|0)[ -]?[17](?:[ -]?\\d){8}$";

    // ------------------------------------------------------------------ public input

    public record LeadCreate(
            @NotBlank @Size(max = 120) String fullName,
            @Email @Size(max = 180) String email,
            @NotBlank @Pattern(regexp = KE_PHONE, message = "Enter a valid Kenyan phone number") String phone,
            @NotNull ClientType clientType,
            @NotNull Division division,
            @Size(max = 100) String serviceType,
            PropertyType propertyType,
            @NotBlank @Size(max = 160) String location,
            BudgetRange budgetRange,
            @Size(max = 2000) String message,
            @AssertTrue(message = "Please agree to the privacy terms so we can contact you") boolean consent,
            /** Honeypot field: real users never fill it. Bots do. */
            String website) {}

    public record RequestCreate(
            @NotBlank @Size(max = 120) String requesterName,
            @NotBlank @Pattern(regexp = KE_PHONE, message = "Enter a valid Kenyan phone number") String phone,
            @Email @Size(max = 180) String email,
            @NotNull RequesterRole requesterRole,
            @NotBlank @Size(max = 160) String propertyName,
            @Size(max = 30) String unitNumber,
            @NotBlank @Size(max = 160) String location,
            @NotNull RequestCategory category,
            @Size(max = 60) String subType,
            @NotNull Urgency urgency,
            @NotBlank @Size(min = 10, max = 2000, message = "Describe the problem in at least 10 characters") String description,
            @AssertTrue(message = "Please agree to the privacy terms so we can contact you") boolean consent,
            String website) {}

    public record Receipt(String reference, String message) {}

    public record TrackResult(String reference, RequestStatus status, RequestCategory category, Urgency urgency,
                              String propertyName, Instant createdAt, Instant updatedAt) {
        public static TrackResult from(ServiceRequest r) {
            return new TrackResult(r.getReference(), r.getStatus(), r.getCategory(), r.getUrgency(),
                    r.getPropertyName(), r.getCreatedAt(), r.getUpdatedAt());
        }
    }

    // ------------------------------------------------------------------ auth

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}

    public record LoginResult(String token, Instant expiresAt, String fullName, Role role) {}

    public record SetPasswordRequest(
            @NotBlank String token,
            @NotBlank @Size(min = 10, max = 72, message = "Password must be 10 to 72 characters") String newPassword,
            boolean consent) {}

    public record ForgotPasswordRequest(@NotBlank @Email String email) {}

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 10, max = 72, message = "Password must be 10 to 72 characters") String newPassword) {}

    public record MessageResponse(String message) {}

    // ------------------------------------------------------------------ admin input

    public record LeadStatusUpdate(@NotNull LeadStatus status, @Size(max = 500) String note) {}

    public record RequestStatusUpdate(@NotNull RequestStatus status, @Size(max = 500) String note) {}

    /** userId = null unassigns. */
    public record AssignRequest(Long userId) {}

    public record UserCreate(
            @NotBlank @Size(max = 120) String fullName,
            @NotBlank @Email @Size(max = 180) String email,
            @NotBlank @Size(min = 10, max = 72, message = "Password must be 10 to 72 characters") String password,
            @NotNull Role role) {}

    // ------------------------------------------------------------------ admin output

    public record UserView(Long id, String fullName, String email, Role role, boolean active) {
        public static UserView from(User u) {
            return new UserView(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.isActive());
        }
    }

    public record LeadView(Long id, String reference, String fullName, String email, String phone,
                           ClientType clientType, Division division, String serviceType, PropertyType propertyType,
                           String location, BudgetRange budgetRange, String message, LeadStatus status,
                           Long assignedToId, String assignedToName, Instant createdAt, Instant updatedAt) {
        public static LeadView from(Lead l) {
            User a = l.getAssignedTo();
            return new LeadView(l.getId(), l.getReference(), l.getFullName(), l.getEmail(), l.getPhone(),
                    l.getClientType(), l.getDivision(), l.getServiceType(), l.getPropertyType(),
                    l.getLocation(), l.getBudgetRange(), l.getMessage(), l.getStatus(),
                    a == null ? null : a.getId(), a == null ? null : a.getFullName(),
                    l.getCreatedAt(), l.getUpdatedAt());
        }
    }

    public record RequestView(Long id, String reference, String requesterName, String phone, String email,
                              RequesterRole requesterRole, String propertyName, String unitNumber, String location,
                              RequestCategory category, String subType, Urgency urgency, String description,
                              RequestStatus status, Long assignedToId, String assignedToName,
                              BigDecimal approvalLimit, String declineReason, CostBearer costBearer,
                              BigDecimal quotedAmount, BigDecimal finalCost, Instant scheduledAt,
                              Long vendorId, String vendorName, String completionNotes,
                              Instant createdAt, Instant updatedAt, Instant completedAt) {
        public static RequestView from(ServiceRequest r) {
            User a = r.getAssignedTo();
            Vendor v = r.getVendor();
            return new RequestView(r.getId(), r.getReference(), r.getRequesterName(), r.getPhone(), r.getEmail(),
                    r.getRequesterRole(), r.getPropertyName(), r.getUnitNumber(), r.getLocation(),
                    r.getCategory(), r.getSubType(), r.getUrgency(), r.getDescription(), r.getStatus(),
                    a == null ? null : a.getId(), a == null ? null : a.getFullName(),
                    r.getApprovalLimit(), r.getDeclineReason(), r.getCostBearer(),
                    r.getQuotedAmount(), r.getFinalCost(), r.getScheduledAt(),
                    v == null ? null : v.getId(), v == null ? null : v.getFullName(),
                    r.getCompletionNotes(), r.getCreatedAt(), r.getUpdatedAt(), r.getCompletedAt());
        }
    }

    public record HistoryEntry(String fromStatus, String toStatus, String changedBy, String note, Instant changedAt) {}

    public record LeadDetail(LeadView lead, List<HistoryEntry> history, List<LeadStatus> allowedNextStatuses) {}

    public record RequestDetail(RequestView request, List<HistoryEntry> history,
                                List<RequestStatus> allowedNextStatuses) {}

    public record PageOf<T>(List<T> items, int page, int size, long totalElements, int totalPages) {
        public static <E, T> PageOf<T> of(Page<E> p, Function<E, T> mapper) {
            return new PageOf<>(p.getContent().stream().map(mapper).toList(),
                    p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
        }
    }

    public record Summary(long newLeads, long leadsLast7Days, long openRequests, long emergencyOpen,
                          Map<String, Long> leadsByStatus, Map<String, Long> requestsByStatus) {}

    /** Error body returned for every non-2xx response. */
    public record ErrorBody(Instant timestamp, int status, String error, String message,
                            Map<String, String> fieldErrors) {}

    // ------------------------------------------------------------------ Phase 1: properties, units, tenancies

    public record ClientCreate(
            @NotBlank @Size(max = 120) String fullName,
            @Size(max = 160) String companyName,
            @Email @Size(max = 180) String email,
            @NotBlank @Pattern(regexp = KE_PHONE, message = "Enter a valid Kenyan phone number") String phone,
            @Size(max = 20) String clientType,
            Long sourceLeadId,
            boolean createLogin,
            RentCollectionMethod rentCollectionMethod,
            @Size(max = 40) String paybillOrTill,
            @Size(max = 80) String accountFormat) {}

    public record ClientView(
            Long id, String fullName, String companyName, String email, String phone,
            String clientType, Long userId, boolean active, Instant terminatedAt,
            Instant createdAt, String inviteToken, RentCollectionMethod rentCollectionMethod,
            String paybillOrTill, String accountFormat) {
        public static ClientView from(Client c, String inviteToken) {
            return new ClientView(c.getId(), c.getFullName(), c.getCompanyName(), c.getEmail(),
                    c.getPhone(), c.getClientType(), c.getUser() == null ? null : c.getUser().getId(),
                    c.isActive(), c.getTerminatedAt(), c.getCreatedAt(), inviteToken,
                    c.getRentCollectionMethod(), c.getPaybillOrTill(), c.getAccountFormat());
        }
    }

    public record RentCollectionUpdate(
            @NotNull RentCollectionMethod rentCollectionMethod,
            @NotBlank @Size(max = 40) String paybillOrTill,
            @Size(max = 80) String accountFormat) {}

    public record RentCollectionView(
            RentCollectionMethod rentCollectionMethod, String paybillOrTill, String accountFormat) {}

    public record PropertyCreate(
            @NotNull Long clientId,
            @NotBlank @Size(max = 160) String name,
            @NotBlank @Size(max = 250) String address,
            @NotBlank @Size(max = 60) String county,
            @NotNull PropertySegment segment,
            @Min(1) int unitCount) {}

    public record PropertyView(
            Long id, Long clientId, String clientName, String name, String address,
            String county, PropertySegment segment, int unitCount,
            String paybillOrTill, String accountFormat,
            boolean listingConfirmed, Instant listingConfirmedAt,
            BigDecimal latitude, BigDecimal longitude, Instant createdAt) {
        public static PropertyView from(Property p) {
            return new PropertyView(p.getId(), p.getClient().getId(), p.getClient().getFullName(),
                    p.getName(), p.getAddress(), p.getCounty(), p.getSegment(), p.getUnitCount(),
                    p.getPaybillOrTill(), p.getAccountFormat(),
                    p.isListingConfirmed(), p.getListingConfirmedAt(),
                    p.getLatitude(), p.getLongitude(), p.getCreatedAt());
        }
    }

    public record PropertyLocationUpdate(
            @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude) {}

    public record UnitCreate(
            @NotBlank @Size(max = 30) String unitNumber,
            @Size(max = 40) String floorLabel,
            @Size(max = 40) String unitType,
            @DecimalMin("0.00") BigDecimal monthlyRent) {}

    public record UnitView(
            Long id, Long propertyId, String propertyName, String unitNumber, String floorLabel,
            String unitType, BigDecimal monthlyRent, boolean active, boolean listedForRent,
            String activeTenantName, Long activeTenancyId) {}

    public record UnitImportRequest(@NotBlank String csv) {}

    public record UnitImportResult(int created, int skipped, List<String> errors) {}

    public record TenancyCreate(
            @NotNull Long unitId,
            @NotBlank @Size(max = 120) String fullName,
            @Email @Size(max = 180) String email,
            @NotBlank @Pattern(regexp = KE_PHONE, message = "Enter a valid Kenyan phone number") String phone,
            @NotNull LocalDate startDate) {}

    public record TenancyView(
            Long id, Long unitId, String unitNumber, Long propertyId, String propertyName,
            Long tenantUserId, String tenantName, String tenantEmail, String tenantPhone,
            boolean tenantActive, boolean passwordSet, LocalDate startDate, LocalDate endDate,
            TenancyStatus status, String inviteToken) {}

    public record TenantUnitView(
            Long tenancyId, Long unitId, String unitNumber, String floorLabel, String unitType,
            BigDecimal monthlyRent, Long propertyId, String propertyName, String address,
            String county, String landlordName, LocalDate startDate) {}

    public record TenantRequestCreate(
            @NotNull RequestCategory category,
            @Size(max = 60) String subType,
            @NotNull Urgency urgency,
            @NotBlank @Size(min = 10, max = 2000, message = "Describe the problem in at least 10 characters") String description) {}

    public record MeProfileView(UserView user, List<PropertyView> properties, TenantUnitView unit) {}

    // ------------------------------------------------------------------ Phase 2: maintenance workflow

    public record LandlordApproveRequest(
            @DecimalMin("0.00") BigDecimal approvalLimit,
            CostBearer costBearer,
            @Size(max = 500) String note) {}

    public record LandlordDeclineRequest(
            @NotBlank @Size(max = 500) String reason) {}

    public record ApprovalRuleUpdate(
            @DecimalMin("0.00") BigDecimal autoApproveLimit,
            boolean emergencyPreapproved,
            CleaningPayer cleaningPayer) {}

    public record ApprovalRuleView(
            Long propertyId, String propertyName, BigDecimal autoApproveLimit,
            boolean emergencyPreapproved, CleaningPayer cleaningPayer, Instant updatedAt) {
        public static ApprovalRuleView from(Property p, ApprovalRule r) {
            return new ApprovalRuleView(p.getId(), p.getName(),
                    r == null ? null : r.getAutoApproveLimit(),
                    r == null || r.isEmergencyPreapproved(),
                    r == null ? CleaningPayer.TENANT : r.getCleaningPayer(),
                    r == null ? null : r.getUpdatedAt());
        }
    }

    public record VendorCreate(
            @NotBlank @Size(max = 120) String fullName,
            @Size(max = 160) String companyName,
            @NotNull RequestCategory trade,
            @NotBlank @Pattern(regexp = KE_PHONE, message = "Enter a valid Kenyan phone number") String phone,
            @Email @Size(max = 180) String email,
            @Size(max = 500) String notes) {}

    public record VendorView(
            Long id, String fullName, String companyName, RequestCategory trade,
            String phone, String email, boolean active, String notes) {
        public static VendorView from(Vendor v) {
            return new VendorView(v.getId(), v.getFullName(), v.getCompanyName(), v.getTrade(),
                    v.getPhone(), v.getEmail(), v.isActive(), v.getNotes());
        }
    }

    public record QuoteRequest(
            @NotNull @DecimalMin("0.00") BigDecimal quotedAmount,
            CostBearer costBearer,
            @Size(max = 500) String note) {}

    public record ScheduleRequest(
            Long vendorId,
            @NotNull Instant scheduledAt,
            @Size(max = 500) String note) {}

    public record CompleteRequest(
            @DecimalMin("0.00") BigDecimal finalCost,
            @Size(max = 1000) String completionNotes) {}

    public record AttachmentView(
            Long id, AttachmentStage stage, String fileName, String contentType,
            long fileSize, Instant createdAt) {
        public static AttachmentView from(RequestAttachment a) {
            return new AttachmentView(a.getId(), a.getStage(), a.getFileName(),
                    a.getContentType(), a.getFileSize(), a.getCreatedAt());
        }
    }

    // ------------------------------------------------------------------ Phase 3: cleaning service catalog & bookings

    public record ServiceItemCreate(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 120) String name,
            @Size(max = 500) String description,
            @NotNull @DecimalMin("0.00") BigDecimal basePrice,
            @NotNull @DecimalMin("0.00") BigDecimal pricePerBedroom,
            @Min(15) int durationMinutes) {}

    public record ServiceItemUpdate(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 500) String description,
            @NotNull @DecimalMin("0.00") BigDecimal basePrice,
            @NotNull @DecimalMin("0.00") BigDecimal pricePerBedroom,
            @Min(15) int durationMinutes) {}

    public record ServiceItemView(
            Long id, String code, String name, String description,
            BigDecimal basePrice, BigDecimal pricePerBedroom, int durationMinutes, boolean active,
            BigDecimal estimatedPrice) {
        public static ServiceItemView from(CleaningServiceItem s, BigDecimal estimatedPrice) {
            return new ServiceItemView(s.getId(), s.getCode(), s.getName(), s.getDescription(),
                    s.getBasePrice(), s.getPricePerBedroom(), s.getDurationMinutes(), s.isActive(), estimatedPrice);
        }
    }

    public record CleaningBookingCreate(
            @NotNull Long serviceId,
            @NotNull LocalDate scheduledDate,
            @NotNull TimeSlot timeSlot,
            @NotNull BookingRecurrence recurrence,
            @NotNull PaymentMethod paymentMethod,
            @Size(max = 60) String paymentRef,
            @Size(max = 500) String notes) {}

    public record CleaningBookingAction(
            Long cleanerId,
            @NotNull BookingStatus status) {}

    public record CleaningBookingView(
            Long id, String reference, Long serviceId, String serviceName,
            Long unitId, String unitNumber, String propertyName,
            Long bookedById, String bookedByName,
            LocalDate scheduledDate, TimeSlot timeSlot, BookingRecurrence recurrence,
            BigDecimal quotedPrice, CleaningPayer payer, PaymentMethod paymentMethod,
            PaymentStatus paymentStatus, String paymentRef,
            BookingStatus status, Long cleanerId, String cleanerName, String notes,
            Instant createdAt) {
        public static CleaningBookingView from(CleaningBooking b) {
            return new CleaningBookingView(
                    b.getId(), b.getReference(), b.getService().getId(), b.getService().getName(),
                    b.getUnit().getId(), b.getUnit().getUnitNumber(), b.getUnit().getProperty().getName(),
                    b.getBookedBy().getId(), b.getBookedBy().getFullName(),
                    b.getScheduledDate(), b.getTimeSlot(), b.getRecurrence(),
                    b.getQuotedPrice(), b.getPayer(), b.getPaymentMethod(),
                    b.getPaymentStatus(), b.getPaymentRef(),
                    b.getStatus(), b.getCleaner() == null ? null : b.getCleaner().getId(),
                    b.getCleaner() == null ? null : b.getCleaner().getFullName(),
                    b.getNotes(), b.getCreatedAt());
        }
    }

    // ------------------------------------------------------------------ Phase 4: rent collection & statements

    public record PropertyBillingUpdate(
            @Size(max = 40) String paybillOrTill,
            @Size(max = 60) String accountFormat,
            @NotNull FeeType feeType,
            @NotNull @DecimalMin("0.00") BigDecimal feeValue) {}

    public record PropertyBillingView(
            Long propertyId, String propertyName, String paybillOrTill, String accountFormat,
            FeeType feeType, BigDecimal feeValue) {}

    public record LeaseUpsert(
            @NotNull @DecimalMin("0.00") BigDecimal monthlyRent,
            @Min(1) @Max(28) int dueDay,
            @DecimalMin("0.00") BigDecimal depositAmount) {}

    public record RentChargeView(
            Long id, String billingMonth, BigDecimal amountDue, BigDecimal amountPaid,
            BigDecimal balance, LocalDate dueDate) {}

    public record PaymentSubmitRequest(
            Long rentChargeId,
            @NotBlank @Size(min = 6, max = 40) String mpesaCode,
            @NotNull @DecimalMin("1.00") BigDecimal amount,
            @NotNull LocalDate paidDate,
            @Size(max = 300) String notes) {}

    public record PaymentRejectRequest(
            @NotBlank @Size(max = 300) String reason) {}

    public record PaymentSubmissionView(
            Long id, Long tenancyId, String unitNumber, String propertyName, String tenantName,
            String billingMonth, String mpesaCode, BigDecimal amount, LocalDate paidDate,
            String notes, SubmissionStatus status, String rejectionReason, Instant createdAt) {}

    public record TenantRentSummary(
            String paybillOrTill, String accountFormat, String unitNumber, String propertyName,
            BigDecimal monthlyRent, int dueDay, List<RentChargeView> charges,
            List<PaymentSubmissionView> submissions) {}

    public record StatementGenerateRequest(
            @NotNull Long propertyId,
            @NotBlank @Pattern(regexp = "^\\d{4}-\\d{2}$", message = "Use YYYY-MM format") String billingMonth) {}

    public record StatementView(
            Long id, Long propertyId, String propertyName, String billingMonth,
            BigDecimal rentCollected, BigDecimal managementFee, BigDecimal maintenanceDeductions,
            BigDecimal netToLandlord, Instant generatedAt) {}

    public record FeeInvoiceView(
            Long id, String reference, Long propertyId, String propertyName,
            String billingMonth, BigDecimal amount, InvoiceStatus status, Instant paidAt) {}

    // ------------------------------------------------------------------ Phase 5: construction projects

    public record ProjectCreate(
            @NotNull Long clientId,
            @NotBlank @Size(max = 160) String name,
            @NotBlank @Size(max = 160) String location,
            @Size(max = 2000) String description,
            @NotNull @DecimalMin("0.00") BigDecimal contractValue,
            @DecimalMin("0.00") BigDecimal contingencyPct,
            LocalDate startDate,
            LocalDate targetEndDate,
            Long siteManagerId) {}

    public record ConvertLeadRequest(
            Long clientId,
            @Size(max = 160) String projectName,
            @NotNull @DecimalMin("0.00") BigDecimal contractValue) {}

    public record ProjectStatusUpdate(@NotNull ProjectStatus status) {}

    public record ProjectView(
            Long id, String reference, Long clientId, String clientName, Long sourceLeadId,
            String name, String location, String description, BigDecimal contractValue,
            BigDecimal contingencyPct, ProjectStatus status, LocalDate startDate,
            LocalDate targetEndDate, Long siteManagerId, String siteManagerName, Instant createdAt) {}

    public record StageCreate(
            @NotBlank @Size(max = 120) String name,
            @Min(1) int sortOrder,
            LocalDate targetDate) {}

    public record StageStatusUpdate(@NotNull StageStatus status) {}

    public record StageView(
            Long id, String name, int sortOrder, StageStatus status, LocalDate targetDate, Instant completedAt) {}

    public record BudgetLineCreate(
            @NotBlank @Size(max = 80) String category,
            @NotBlank @Size(max = 200) String description,
            @NotNull @DecimalMin("0.00") BigDecimal estimatedAmount,
            @DecimalMin("0.00") BigDecimal actualAmount) {}

    public record BudgetLineView(
            Long id, String category, String description, BigDecimal estimatedAmount, BigDecimal actualAmount) {}

    public record SiteUpdateCreate(
            Long stageId,
            @NotBlank @Size(max = 140) String title,
            @NotBlank @Size(max = 2000) String notes,
            @Size(max = 300) String photoUrl) {}

    public record SiteUpdateView(
            Long id, Long stageId, String stageName, String authorName,
            String title, String notes, String photoUrl, Instant createdAt) {}

    public record SubcontractorCreate(
            Long vendorId,
            @NotBlank @Size(max = 140) String companyOrName,
            @NotBlank @Size(max = 60) String trade,
            @Size(max = 20) String phone,
            @DecimalMin("0.00") BigDecimal agreedAmount) {}

    public record SubcontractorView(
            Long id, Long vendorId, String companyOrName, String trade, String phone, BigDecimal agreedAmount) {}

    public record CertificateCreate(
            Long stageId,
            @NotBlank @Size(max = 140) String title,
            @NotNull @DecimalMin("1.00") BigDecimal amount) {}

    public record CertificateView(
            Long id, String reference, Long stageId, String stageName, String title,
            BigDecimal amount, CertificateStatus status, Instant issuedAt, Instant paidAt) {}

    public record ProjectDetail(
            ProjectView project,
            List<StageView> stages,
            List<BudgetLineView> budgetLines,
            List<SiteUpdateView> updates,
            List<SubcontractorView> subcontractors,
            List<CertificateView> certificates,
            BigDecimal totalEstimated,
            BigDecimal totalActual) {}

    // ------------------------------------------------------------------ Phase 6: reporting & analytics

    public record DivisionRevenue(
            BigDecimal managementFeesPaid,
            BigDecimal managementFeesUnpaid,
            BigDecimal cleaningRevenue,
            BigDecimal constructionPaid,
            BigDecimal constructionIssued) {}

    public record PortfolioStats(
            long activeClients,
            long totalProperties,
            long totalUnits,
            long occupiedUnits,
            long repeatClients) {}

    public record MaintenanceStats(
            long totalRequests,
            long openRequests,
            long completedRequests,
            double avgCompletionHours,
            Map<String, Long> byCategory) {}

    public record VendorPerformanceRow(
            Long vendorId,
            String vendorName,
            RequestCategory trade,
            long totalJobs,
            long completedJobs,
            BigDecimal totalSpend) {}

    public record ReportSummary(
            DivisionRevenue revenue,
            PortfolioStats portfolio,
            MaintenanceStats maintenance,
            List<VendorPerformanceRow> vendorPerformance) {}

    // ------------------------------------------------------------------ House hunting & property media

    public record PropertyMediaView(
            Long id, Long propertyId, Long unitId, String unitNumber, String mediaType,
            String fileName, String contentType, long fileSize, String caption, Instant createdAt) {
        public static PropertyMediaView from(PropertyMedia m) {
            return new PropertyMediaView(m.getId(), m.getProperty().getId(),
                    m.getUnit() == null ? null : m.getUnit().getId(),
                    m.getUnit() == null ? null : m.getUnit().getUnitNumber(),
                    m.getMediaType(), m.getFileName(), m.getContentType(), m.getFileSize(),
                    m.getCaption(), m.getCreatedAt());
        }
    }

    public record HouseHuntingListing(
            Long unitId, Long propertyId, String propertyName, String address, String county,
            PropertySegment segment, String unitNumber, String floorLabel, String unitType,
            BigDecimal monthlyRent, BigDecimal latitude, BigDecimal longitude,
            List<PropertyMediaView> media) {}
}
