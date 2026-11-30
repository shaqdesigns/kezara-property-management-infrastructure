package com.kezara.platform.domain;

import com.kezara.platform.domain.Enums.ProjectStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "projects")
@Getter
@Setter
@NoArgsConstructor
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reference", nullable = false, unique = true, length = 20)
    private String reference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;

    @Column(name = "source_lead_id")
    private Long sourceLeadId;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "location", nullable = false, length = 160)
    private String location;

    @Column(name = "description", length = 2000)
    private String description;

    @Column(name = "contract_value", nullable = false, precision = 14, scale = 2)
    private BigDecimal contractValue = BigDecimal.ZERO;

    @Column(name = "contingency_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal contingencyPct = new BigDecimal("10.00");

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ProjectStatus status = ProjectStatus.PLANNING;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "target_end_date")
    private LocalDate targetEndDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "site_manager_id")
    private User siteManager;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
