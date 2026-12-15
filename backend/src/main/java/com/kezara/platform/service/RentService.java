package com.kezara.platform.service;

import com.kezara.platform.domain.*;
import com.kezara.platform.domain.Enums.*;
import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.repo.*;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.util.Text;
import com.kezara.platform.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@Service
public class RentService {

    private final PropertyRepository properties;
    private final FeeRuleRepository feeRules;
    private final TenancyRepository tenancies;
    private final LeaseRepository leases;
    private final RentChargeRepository charges;
    private final PaymentSubmissionRepository submissions;
    private final PaymentRepository payments;
    private final StatementRepository statements;
    private final FeeInvoiceRepository invoices;
    private final ServiceRequestRepository serviceRequests;
    private final UserRepository users;
    private final ReferenceGenerator references;

    public RentService(PropertyRepository properties, FeeRuleRepository feeRules,
                       TenancyRepository tenancies, LeaseRepository leases,
                       RentChargeRepository charges, PaymentSubmissionRepository submissions,
                       PaymentRepository payments, StatementRepository statements,
                       FeeInvoiceRepository invoices, ServiceRequestRepository serviceRequests,
                       UserRepository users, ReferenceGenerator references) {
        this.properties = properties;
        this.feeRules = feeRules;
        this.tenancies = tenancies;
        this.leases = leases;
        this.charges = charges;
        this.submissions = submissions;
        this.payments = payments;
        this.statements = statements;
        this.invoices = invoices;
        this.serviceRequests = serviceRequests;
        this.users = users;
        this.references = references;
    }

    // ------------------------------------------------------------------ admin: billing & charges

    @Transactional(readOnly = true)
    public List<PropertyBillingView> listPropertyBilling() {
        return properties.findAllByOrderByNameAsc().stream().map(p -> {
            FeeRule rule = feeRules.findByPropertyId(p.getId()).orElse(null);
            return new PropertyBillingView(p.getId(), p.getName(), p.getPaybillOrTill(), p.getAccountFormat(),
                    rule == null ? FeeType.PERCENTAGE : rule.getFeeType(),
                    rule == null ? new BigDecimal("8.00") : rule.getFeeValue());
        }).toList();
    }

    @Transactional
    public PropertyBillingView updatePropertyBilling(Long propertyId, PropertyBillingUpdate in) {
        Property p = properties.findById(propertyId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Property not found"));
        p.setPaybillOrTill(Text.clean(in.paybillOrTill()));
        p.setAccountFormat(Text.clean(in.accountFormat()));
        properties.save(p);

        FeeRule rule = feeRules.findByPropertyId(p.getId()).orElseGet(() -> {
            FeeRule fr = new FeeRule();
            fr.setProperty(p);
            return fr;
        });
        rule.setFeeType(in.feeType());
        rule.setFeeValue(in.feeValue());
        feeRules.save(rule);
        return new PropertyBillingView(p.getId(), p.getName(), p.getPaybillOrTill(), p.getAccountFormat(),
                rule.getFeeType(), rule.getFeeValue());
    }

    @Transactional
    public void upsertLease(Long tenancyId, LeaseUpsert in) {
        Tenancy t = tenancies.findById(tenancyId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tenancy not found"));
        Lease l = leases.findByTenancyId(tenancyId).orElseGet(() -> {
            Lease created = new Lease();
            created.setTenancy(t);
            return created;
        });
        l.setMonthlyRent(in.monthlyRent());
        l.setDueDay(in.dueDay());
        l.setDepositAmount(in.depositAmount());
        leases.save(l);
    }

    @Transactional
    public int generateMonthlyCharges(String billingMonth) {
        YearMonth ym;
        try {
            ym = YearMonth.parse(billingMonth);
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Use YYYY-MM format");
        }
        int created = 0;
        for (Property p : properties.findAll()) {
            for (Tenancy t : tenancies.findByUnitPropertyIdOrderByStartDateDesc(p.getId())) {
                if (t.getStatus() != TenancyStatus.ACTIVE) continue;
                Lease lease = leases.findByTenancyId(t.getId()).orElseGet(() -> {
                    if (t.getUnit().getMonthlyRent() == null) return null;
                    Lease auto = new Lease();
                    auto.setTenancy(t);
                    auto.setMonthlyRent(t.getUnit().getMonthlyRent());
                    auto.setDueDay(5);
                    return leases.save(auto);
                });
                if (lease == null) continue;
                if (charges.findByLeaseIdAndBillingMonth(lease.getId(), billingMonth).isPresent()) continue;

                RentCharge rc = new RentCharge();
                rc.setLease(lease);
                rc.setBillingMonth(billingMonth);
                rc.setAmountDue(lease.getMonthlyRent());
                int day = Math.min(lease.getDueDay(), ym.lengthOfMonth());
                rc.setDueDate(ym.atDay(day));
                charges.save(rc);
                created++;
            }
        }
        return created;
    }

    // ------------------------------------------------------------------ tenant

    @Transactional(readOnly = true)
    public TenantRentSummary tenantRentSummary(AuthUser tenant) {
        Tenancy t = tenancies.findFirstByTenantIdAndStatusOrderByStartDateDesc(tenant.id(), TenancyStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "You do not have an active tenancy"));
        PropertyUnit u = t.getUnit();
        Property p = u.getProperty();
        Lease lease = leases.findByTenancyId(t.getId()).orElse(null);

        List<Payment> confirmed = payments.findByTenancyIdOrderByPaidDateDesc(t.getId());
        List<RentChargeView> chargeViews = charges.findByLeaseTenancyIdOrderByBillingMonthDesc(t.getId()).stream()
                .map(rc -> {
                    BigDecimal paid = confirmed.stream()
                            .filter(pay -> pay.getRentCharge() != null && pay.getRentCharge().getId().equals(rc.getId()))
                            .map(Payment::getAmount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    BigDecimal bal = rc.getAmountDue().subtract(paid).max(BigDecimal.ZERO);
                    return new RentChargeView(rc.getId(), rc.getBillingMonth(), rc.getAmountDue(), paid, bal, rc.getDueDate());
                }).toList();

        List<PaymentSubmissionView> subViews = submissions.findByTenancyIdOrderByCreatedAtDesc(t.getId()).stream()
                .map(RentService::toSubmissionView)
                .toList();

        BigDecimal rent = lease != null ? lease.getMonthlyRent() : u.getMonthlyRent();
        int dueDay = lease != null ? lease.getDueDay() : 5;
        String paybill = p.getPaybillOrTill() != null ? p.getPaybillOrTill() : p.getClient().getPaybillOrTill();
        String accountFormat = p.getAccountFormat() != null ? p.getAccountFormat() : p.getClient().getAccountFormat();
        return new TenantRentSummary(paybill, accountFormat, u.getUnitNumber(),
                p.getName(), rent, dueDay, chargeViews, subViews);
    }

    @Transactional
    public PaymentSubmissionView submitPayment(AuthUser tenant, PaymentSubmitRequest in) {
        Tenancy t = tenancies.findFirstByTenantIdAndStatusOrderByStartDateDesc(tenant.id(), TenancyStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "You do not have an active tenancy"));
        String code = in.mpesaCode().trim().toUpperCase();
        if (payments.existsByMpesaCodeIgnoreCase(code)
                || submissions.existsByMpesaCodeIgnoreCaseAndStatus(code, SubmissionStatus.SUBMITTED)) {
            throw new ApiException(HttpStatus.CONFLICT, "This M-Pesa reference has already been submitted or confirmed");
        }
        RentCharge rc = null;
        if (in.rentChargeId() != null) {
            rc = charges.findById(in.rentChargeId())
                    .filter(c -> c.getLease().getTenancy().getId().equals(t.getId()))
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rent charge not found"));
        }
        PaymentSubmission sub = new PaymentSubmission();
        sub.setTenancy(t);
        sub.setRentCharge(rc);
        sub.setMpesaCode(code);
        sub.setAmount(in.amount());
        sub.setPaidDate(in.paidDate());
        sub.setNotes(Text.clean(in.notes()));
        sub.setStatus(SubmissionStatus.SUBMITTED);
        return toSubmissionView(submissions.save(sub));
    }

    // ------------------------------------------------------------------ landlord

    @Transactional(readOnly = true)
    public List<PaymentSubmissionView> landlordSubmissions(AuthUser landlord) {
        return submissions.findByTenancyUnitPropertyClientUserIdOrderByCreatedAtDesc(landlord.id()).stream()
                .map(RentService::toSubmissionView)
                .toList();
    }

    @Transactional
    public PaymentSubmissionView confirmSubmission(AuthUser landlord, Long submissionId) {
        PaymentSubmission sub = submissions.findByIdAndTenancyUnitPropertyClientUserId(submissionId, landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment submission not found"));
        if (sub.getStatus() != SubmissionStatus.SUBMITTED) {
            throw new ApiException(HttpStatus.CONFLICT, "Submission is already " + sub.getStatus());
        }
        if (payments.existsByMpesaCodeIgnoreCase(sub.getMpesaCode())) {
            throw new ApiException(HttpStatus.CONFLICT, "Duplicate M-Pesa code: already confirmed");
        }
        User reviewer = users.findById(landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
        sub.setStatus(SubmissionStatus.CONFIRMED);
        sub.setReviewedBy(reviewer);
        sub.setReviewedAt(Instant.now());
        submissions.save(sub);

        Payment p = new Payment();
        p.setSubmission(sub);
        p.setTenancy(sub.getTenancy());
        p.setRentCharge(sub.getRentCharge());
        p.setMpesaCode(sub.getMpesaCode());
        p.setAmount(sub.getAmount());
        p.setPaidDate(sub.getPaidDate());
        p.setConfirmedBy(reviewer);
        payments.save(p);
        return toSubmissionView(sub);
    }

    @Transactional
    public PaymentSubmissionView rejectSubmission(AuthUser landlord, Long submissionId, String reason) {
        PaymentSubmission sub = submissions.findByIdAndTenancyUnitPropertyClientUserId(submissionId, landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment submission not found"));
        if (sub.getStatus() != SubmissionStatus.SUBMITTED) {
            throw new ApiException(HttpStatus.CONFLICT, "Submission is already " + sub.getStatus());
        }
        User reviewer = users.findById(landlord.id()).orElse(null);
        sub.setStatus(SubmissionStatus.REJECTED);
        sub.setReviewedBy(reviewer);
        sub.setReviewedAt(Instant.now());
        sub.setRejectionReason(reason.trim());
        return toSubmissionView(submissions.save(sub));
    }

    @Transactional(readOnly = true)
    public List<StatementView> landlordStatements(AuthUser landlord) {
        return statements.findByPropertyClientUserIdOrderByBillingMonthDescGeneratedAtDesc(landlord.id()).stream()
                .map(RentService::toStatementView)
                .toList();
    }

    // ------------------------------------------------------------------ admin: statements & fee invoices

    @Transactional
    public StatementView generateStatement(Long propertyId, String billingMonth, AuthUser actor) {
        YearMonth ym;
        try {
            ym = YearMonth.parse(billingMonth);
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Use YYYY-MM format");
        }
        Property p = properties.findById(propertyId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Property not found"));
        if (statements.findByPropertyIdAndBillingMonth(propertyId, billingMonth).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Statement already exists for " + billingMonth);
        }

        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        BigDecimal rentCollected = payments.findByTenancyUnitPropertyId(propertyId).stream()
                .filter(pay -> (pay.getRentCharge() != null && billingMonth.equals(pay.getRentCharge().getBillingMonth()))
                        || (!pay.getPaidDate().isBefore(start) && !pay.getPaidDate().isAfter(end)))
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        FeeRule rule = feeRules.findByPropertyId(propertyId).orElse(null);
        FeeType feeType = rule == null ? FeeType.PERCENTAGE : rule.getFeeType();
        BigDecimal feeVal = rule == null ? new BigDecimal("8.00") : rule.getFeeValue();

        BigDecimal managementFee;
        if (feeType == FeeType.PERCENTAGE) {
            managementFee = rentCollected.multiply(feeVal)
                    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
        } else {
            long activeUnits = tenancies.findByUnitPropertyIdOrderByStartDateDesc(propertyId).stream()
                    .filter(t -> t.getStatus() == TenancyStatus.ACTIVE).count();
            managementFee = feeVal.multiply(BigDecimal.valueOf(activeUnits));
        }

        BigDecimal maintenanceDeductions = serviceRequests.findByUnitPropertyClientUserIdOrderByCreatedAtDesc(
                        p.getClient().getUser() != null ? p.getClient().getUser().getId() : -1L).stream()
                .filter(r -> r.getUnit() != null && r.getUnit().getProperty().getId().equals(propertyId)
                        && r.getCostBearer() == CostBearer.LANDLORD
                        && r.getFinalCost() != null
                        && (r.getStatus() == RequestStatus.COMPLETED || r.getStatus() == RequestStatus.CLOSED))
                .map(ServiceRequest::getFinalCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal net = rentCollected.subtract(managementFee).subtract(maintenanceDeductions);

        Statement s = new Statement();
        s.setProperty(p);
        s.setBillingMonth(billingMonth);
        s.setRentCollected(rentCollected);
        s.setManagementFee(managementFee);
        s.setMaintenanceDeductions(maintenanceDeductions);
        s.setNetToLandlord(net);
        s.setGeneratedBy(users.findById(actor.id()).orElse(null));
        s = statements.save(s);

        FeeInvoice inv = new FeeInvoice();
        inv.setStatement(s);
        inv.setReference(references.next("INV", invoices::existsByReference));
        inv.setProperty(p);
        inv.setBillingMonth(billingMonth);
        inv.setAmount(managementFee);
        inv.setStatus(InvoiceStatus.UNPAID);
        invoices.save(inv);

        return toStatementView(s);
    }

    @Transactional(readOnly = true)
    public List<StatementView> listAllStatements() {
        return statements.findAllByOrderByBillingMonthDescGeneratedAtDesc().stream()
                .map(RentService::toStatementView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FeeInvoiceView> listAllFeeInvoices() {
        return invoices.findAllByOrderByBillingMonthDescCreatedAtDesc().stream()
                .map(i -> new FeeInvoiceView(i.getId(), i.getReference(), i.getProperty().getId(),
                        i.getProperty().getName(), i.getBillingMonth(), i.getAmount(), i.getStatus(), i.getPaidAt()))
                .toList();
    }

    @Transactional
    public FeeInvoiceView markInvoicePaid(Long invoiceId) {
        FeeInvoice inv = invoices.findById(invoiceId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Invoice not found"));
        inv.setStatus(InvoiceStatus.PAID);
        inv.setPaidAt(Instant.now());
        inv = invoices.save(inv);
        return new FeeInvoiceView(inv.getId(), inv.getReference(), inv.getProperty().getId(),
                inv.getProperty().getName(), inv.getBillingMonth(), inv.getAmount(), inv.getStatus(), inv.getPaidAt());
    }

    // ------------------------------------------------------------------ mappers

    private static PaymentSubmissionView toSubmissionView(PaymentSubmission s) {
        return new PaymentSubmissionView(
                s.getId(),
                s.getTenancy().getId(),
                s.getTenancy().getUnit().getUnitNumber(),
                s.getTenancy().getUnit().getProperty().getName(),
                s.getTenancy().getTenant().getFullName(),
                s.getRentCharge() == null ? null : s.getRentCharge().getBillingMonth(),
                s.getMpesaCode(),
                s.getAmount(),
                s.getPaidDate(),
                s.getNotes(),
                s.getStatus(),
                s.getRejectionReason(),
                s.getCreatedAt()
        );
    }

    private static StatementView toStatementView(Statement s) {
        return new StatementView(
                s.getId(), s.getProperty().getId(), s.getProperty().getName(), s.getBillingMonth(),
                s.getRentCollected(), s.getManagementFee(), s.getMaintenanceDeductions(),
                s.getNetToLandlord(), s.getGeneratedAt()
        );
    }
}
