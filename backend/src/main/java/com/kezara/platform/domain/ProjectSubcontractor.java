package com.kezara.platform.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "project_subcontractors")
@Getter
@Setter
@NoArgsConstructor
public class ProjectSubcontractor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendor_id")
    private Vendor vendor;

    @Column(name = "company_or_name", nullable = false, length = 140)
    private String companyOrName;

    @Column(name = "trade", nullable = false, length = 60)
    private String trade;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "agreed_amount", precision = 14, scale = 2)
    private BigDecimal agreedAmount;
}
