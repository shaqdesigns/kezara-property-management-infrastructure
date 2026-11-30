package com.kezara.platform.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "statements")
@Getter
@Setter
@NoArgsConstructor
public class Statement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "property_id", nullable = false)
    private Property property;

    @Column(name = "billing_month", nullable = false, length = 7)
    private String billingMonth;

    @Column(name = "rent_collected", nullable = false, precision = 12, scale = 2)
    private BigDecimal rentCollected;

    @Column(name = "management_fee", nullable = false, precision = 12, scale = 2)
    private BigDecimal managementFee;

    @Column(name = "maintenance_deductions", nullable = false, precision = 12, scale = 2)
    private BigDecimal maintenanceDeductions;

    @Column(name = "net_to_landlord", nullable = false, precision = 12, scale = 2)
    private BigDecimal netToLandlord;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "generated_by")
    private User generatedBy;

    @Column(name = "generated_at", nullable = false, updatable = false)
    private Instant generatedAt;

    @PrePersist
    void onCreate() {
        generatedAt = Instant.now();
    }
}
