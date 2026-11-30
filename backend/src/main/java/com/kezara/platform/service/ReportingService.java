package com.kezara.platform.service;

import com.kezara.platform.domain.*;
import com.kezara.platform.domain.Enums.*;
import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.repo.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.*;

@Service
public class ReportingService {

    private final FeeInvoiceRepository feeInvoices;
    private final CleaningBookingRepository cleaningBookings;
    private final PaymentCertificateRepository certificates;
    private final ClientRepository clients;
    private final PropertyRepository properties;
    private final PropertyUnitRepository units;
    private final TenancyRepository tenancies;
    private final ServiceRequestRepository requests;
    private final VendorRepository vendors;

    public ReportingService(FeeInvoiceRepository feeInvoices, CleaningBookingRepository cleaningBookings,
                            PaymentCertificateRepository certificates, ClientRepository clients,
                            PropertyRepository properties, PropertyUnitRepository units,
                            TenancyRepository tenancies, ServiceRequestRepository requests,
                            VendorRepository vendors) {
        this.feeInvoices = feeInvoices;
        this.cleaningBookings = cleaningBookings;
        this.certificates = certificates;
        this.clients = clients;
        this.properties = properties;
        this.units = units;
        this.tenancies = tenancies;
        this.requests = requests;
        this.vendors = vendors;
    }

    @Transactional(readOnly = true)
    public ReportSummary summary() {
        // 1. Revenue by division
        List<FeeInvoice> allInvoices = feeInvoices.findAll();
        BigDecimal feesPaid = allInvoices.stream()
                .filter(i -> i.getStatus() == InvoiceStatus.PAID)
                .map(FeeInvoice::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal feesUnpaid = allInvoices.stream()
                .filter(i -> i.getStatus() == InvoiceStatus.UNPAID)
                .map(FeeInvoice::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal cleaningRev = cleaningBookings.findAll().stream()
                .filter(b -> b.getStatus() != BookingStatus.CANCELLED)
                .map(CleaningBooking::getQuotedPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<PaymentCertificate> allCerts = certificates.findAll();
        BigDecimal constrPaid = allCerts.stream()
                .filter(c -> c.getStatus() == CertificateStatus.PAID)
                .map(PaymentCertificate::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal constrIssued = allCerts.stream()
                .filter(c -> c.getStatus() == CertificateStatus.ISSUED)
                .map(PaymentCertificate::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        DivisionRevenue revenue = new DivisionRevenue(feesPaid, feesUnpaid, cleaningRev, constrPaid, constrIssued);

        // 2. Portfolio & repeat clients (clients with 2+ properties or 2+ units)
        List<Client> allClients = clients.findAll();
        long activeClients = allClients.stream().filter(Client::isActive).count();
        List<Property> allProps = properties.findAll();
        long totalUnits = units.count();
        long occupiedUnits = tenancies.findAll().stream()
                .filter(t -> t.getStatus() == TenancyStatus.ACTIVE)
                .map(t -> t.getUnit().getId())
                .distinct().count();

        Map<Long, Long> propsPerClient = new HashMap<>();
        for (Property p : allProps) {
            propsPerClient.merge(p.getClient().getId(), 1L, Long::sum);
        }
        long repeatClients = propsPerClient.values().stream().filter(c -> c > 1).count();
        PortfolioStats portfolio = new PortfolioStats(activeClients, allProps.size(), totalUnits, occupiedUnits, repeatClients);

        // 3. Maintenance stats & average completion hours
        List<ServiceRequest> allReqs = requests.findAll();
        long openReqs = allReqs.stream().filter(r -> StatusFlow.isOpen(r.getStatus())).count();
        List<ServiceRequest> completed = allReqs.stream()
                .filter(r -> r.getCompletedAt() != null && r.getCreatedAt() != null)
                .toList();
        double avgHours = 0.0;
        if (!completed.isEmpty()) {
            double totalMinutes = completed.stream()
                    .mapToLong(r -> Math.max(0, Duration.between(r.getCreatedAt(), r.getCompletedAt()).toMinutes()))
                    .sum();
            avgHours = BigDecimal.valueOf(totalMinutes / completed.size() / 60.0)
                    .setScale(1, RoundingMode.HALF_UP)
                    .doubleValue();
        }
        Map<String, Long> byCat = new LinkedHashMap<>();
        for (ServiceRequest r : allReqs) {
            byCat.merge(r.getCategory().name(), 1L, Long::sum);
        }
        MaintenanceStats maintenance = new MaintenanceStats(allReqs.size(), openReqs, completed.size(), avgHours, byCat);

        // 4. Vendor performance
        List<VendorPerformanceRow> vendorRows = new ArrayList<>();
        for (Vendor v : vendors.findAllByOrderByFullNameAsc()) {
            List<ServiceRequest> vReqs = allReqs.stream()
                    .filter(r -> r.getVendor() != null && r.getVendor().getId().equals(v.getId()))
                    .toList();
            long vCompleted = vReqs.stream()
                    .filter(r -> r.getStatus() == RequestStatus.COMPLETED || r.getStatus() == RequestStatus.CLOSED)
                    .count();
            BigDecimal vSpend = vReqs.stream()
                    .map(r -> r.getFinalCost() != null ? r.getFinalCost() : BigDecimal.ZERO)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            vendorRows.add(new VendorPerformanceRow(v.getId(), v.getFullName(), v.getTrade(),
                    vReqs.size(), vCompleted, vSpend));
        }

        return new ReportSummary(revenue, portfolio, maintenance, vendorRows);
    }
}
