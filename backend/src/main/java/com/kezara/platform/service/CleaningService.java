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
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class CleaningService {

    private static final Pattern BEDROOM_PATTERN = Pattern.compile("(\\d+)\\s*BR", Pattern.CASE_INSENSITIVE);

    private final ServiceCatalogRepository catalog;
    private final CleaningBookingRepository bookings;
    private final TenancyRepository tenancies;
    private final ApprovalRuleRepository approvalRules;
    private final VendorRepository vendors;
    private final UserRepository users;
    private final ReferenceGenerator references;
    private final NotificationService notifications;

    public CleaningService(ServiceCatalogRepository catalog, CleaningBookingRepository bookings,
                           TenancyRepository tenancies, ApprovalRuleRepository approvalRules,
                           VendorRepository vendors, UserRepository users,
                           ReferenceGenerator references, NotificationService notifications) {
        this.catalog = catalog;
        this.bookings = bookings;
        this.tenancies = tenancies;
        this.approvalRules = approvalRules;
        this.vendors = vendors;
        this.users = users;
        this.references = references;
        this.notifications = notifications;
    }

    // ------------------------------------------------------------------ catalog

    @Transactional(readOnly = true)
    public List<ServiceItemView> listCatalogForAdmin() {
        return catalog.findAllByOrderByBasePriceAsc().stream()
                .map(s -> ServiceItemView.from(s, s.getBasePrice()))
                .toList();
    }

    @Transactional
    public ServiceItemView createCatalogItem(ServiceItemCreate in) {
        String code = in.code().trim().toUpperCase().replaceAll("\\s+", "_");
        if (catalog.existsByCodeIgnoreCase(code)) {
            throw new ApiException(HttpStatus.CONFLICT, "Service code " + code + " already exists");
        }
        CleaningServiceItem s = new CleaningServiceItem();
        s.setCode(code);
        s.setName(in.name().trim());
        s.setDescription(Text.clean(in.description()));
        s.setBasePrice(in.basePrice());
        s.setPricePerBedroom(in.pricePerBedroom());
        s.setDurationMinutes(in.durationMinutes());
        s = catalog.save(s);
        return ServiceItemView.from(s, s.getBasePrice());
    }

    @Transactional
    public ServiceItemView updateCatalogItem(Long id, ServiceItemUpdate in) {
        CleaningServiceItem s = catalog.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Service package not found"));
        s.setName(in.name().trim());
        s.setDescription(Text.clean(in.description()));
        s.setBasePrice(in.basePrice());
        s.setPricePerBedroom(in.pricePerBedroom());
        s.setDurationMinutes(in.durationMinutes());
        s = catalog.save(s);
        return ServiceItemView.from(s, s.getBasePrice());
    }

    @Transactional
    public ServiceItemView toggleCatalogItem(Long id) {
        CleaningServiceItem s = catalog.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Service package not found"));
        s.setActive(!s.isActive());
        s = catalog.save(s);
        return ServiceItemView.from(s, s.getBasePrice());
    }

    // ------------------------------------------------------------------ tenant

    @Transactional(readOnly = true)
    public List<ServiceItemView> listCatalogForTenant(AuthUser tenant) {
        Tenancy active = tenancies.findFirstByTenantIdAndStatusOrderByStartDateDesc(tenant.id(), TenancyStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "You do not have an active tenancy"));
        int bedrooms = parseBedrooms(active.getUnit().getUnitType());
        return catalog.findByActiveTrueOrderByBasePriceAsc().stream()
                .map(s -> ServiceItemView.from(s, computePrice(s, bedrooms)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CleaningBookingView> listTenantBookings(AuthUser tenant) {
        return bookings.findByBookedByIdOrderByScheduledDateDescCreatedAtDesc(tenant.id()).stream()
                .map(CleaningBookingView::from)
                .toList();
    }

    @Transactional
    public CleaningBookingView bookAsTenant(AuthUser tenant, CleaningBookingCreate in) {
        Tenancy active = tenancies.findFirstByTenantIdAndStatusOrderByStartDateDesc(tenant.id(), TenancyStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "You do not have an active tenancy"));
        if (in.scheduledDate().isBefore(LocalDate.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose today or a future date");
        }
        CleaningServiceItem service = catalog.findById(in.serviceId()).filter(CleaningServiceItem::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Cleaning package not found"));
        User user = users.findById(tenant.id())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));

        PropertyUnit unit = active.getUnit();
        int bedrooms = parseBedrooms(unit.getUnitType());
        BigDecimal price = computePrice(service, bedrooms);

        ApprovalRule rule = approvalRules.findByPropertyId(unit.getProperty().getId()).orElse(null);
        CleaningPayer payer = rule != null ? rule.getCleaningPayer() : CleaningPayer.TENANT;

        CleaningBooking b = new CleaningBooking();
        b.setReference(references.next("CLN", bookings::existsByReference));
        b.setService(service);
        b.setUnit(unit);
        b.setBookedBy(user);
        b.setScheduledDate(in.scheduledDate());
        b.setTimeSlot(in.timeSlot());
        b.setRecurrence(in.recurrence());
        b.setQuotedPrice(price);
        b.setPayer(payer);
        b.setPaymentMethod(in.paymentMethod());
        b.setPaymentStatus(PaymentStatus.PENDING);
        b.setPaymentRef(Text.clean(in.paymentRef()));
        b.setNotes(Text.clean(in.notes()));
        b.setStatus(BookingStatus.PENDING);

        if (in.paymentMethod() == PaymentMethod.CASH) {
            // Assign an active cleaning vendor immediately; payment stays PENDING until cash collection.
            vendors.findByActiveTrueAndTradeOrderByFullNameAsc(RequestCategory.CLEANING).stream()
                    .findFirst()
                    .ifPresent(b::setCleaner);
        }

        CleaningBooking saved = bookings.save(b);
        if (in.paymentMethod() == PaymentMethod.MPESA) {
            // Prompt M-Pesa payment before a cleaner is assigned.
            notifications.cleaningPaymentPrompt(saved);
        }
        return CleaningBookingView.from(saved);
    }

    @Transactional
    public CleaningBookingView cancelAsTenant(AuthUser tenant, Long bookingId) {
        CleaningBooking b = bookings.findByIdAndBookedById(bookingId, tenant.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
        if (b.getStatus() == BookingStatus.COMPLETED || b.getStatus() == BookingStatus.CANCELLED) {
            throw new ApiException(HttpStatus.CONFLICT, "This booking can no longer be cancelled");
        }
        b.setStatus(BookingStatus.CANCELLED);
        return CleaningBookingView.from(bookings.save(b));
    }

    // ------------------------------------------------------------------ admin

    @Transactional(readOnly = true)
    public List<CleaningBookingView> listAllBookings() {
        return bookings.findAllByOrderByScheduledDateDescCreatedAtDesc().stream()
                .map(CleaningBookingView::from)
                .toList();
    }

    @Transactional
    public CleaningBookingView updateBooking(Long id, CleaningBookingAction in) {
        CleaningBooking b = bookings.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
        if (in.cleanerId() != null) {
            Vendor cleaner = vendors.findById(in.cleanerId()).filter(Vendor::isActive)
                    .filter(v -> v.getTrade() == RequestCategory.CLEANING)
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Choose an active cleaner"));
            b.setCleaner(cleaner);
        }
        BookingStatus prev = b.getStatus();
        b.setStatus(in.status());
        b = bookings.save(b);

        // If a recurring booking is completed, generate the next scheduled occurrence.
        if (prev != BookingStatus.COMPLETED && in.status() == BookingStatus.COMPLETED
                && b.getRecurrence() != BookingRecurrence.ONE_TIME) {
            int days = b.getRecurrence() == BookingRecurrence.WEEKLY ? 7 : 14;
            CleaningBooking next = new CleaningBooking();
            next.setReference(references.next("CLN", bookings::existsByReference));
            next.setService(b.getService());
            next.setUnit(b.getUnit());
            next.setBookedBy(b.getBookedBy());
            next.setScheduledDate(b.getScheduledDate().plusDays(days));
            next.setTimeSlot(b.getTimeSlot());
            next.setRecurrence(b.getRecurrence());
            next.setQuotedPrice(b.getQuotedPrice());
            next.setPayer(b.getPayer());
            next.setPaymentMethod(b.getPaymentMethod());
            next.setPaymentStatus(PaymentStatus.PENDING);
            next.setCleaner(b.getCleaner());
            next.setStatus(BookingStatus.CONFIRMED);
            next.setNotes("Recurring booking from " + b.getReference());
            bookings.save(next);
        }
        return CleaningBookingView.from(b);
    }

    // ------------------------------------------------------------------ helpers

    static int parseBedrooms(String unitType) {
        if (unitType == null || unitType.isBlank()) return 1;
        if (unitType.toLowerCase().contains("studio") || unitType.toLowerCase().contains("bedsitter")) return 0;
        Matcher m = BEDROOM_PATTERN.matcher(unitType);
        if (m.find()) {
            return Integer.parseInt(m.group(1));
        }
        return 1;
    }

    static BigDecimal computePrice(CleaningServiceItem s, int bedrooms) {
        return s.getBasePrice().add(s.getPricePerBedroom().multiply(BigDecimal.valueOf(bedrooms)));
    }
}
