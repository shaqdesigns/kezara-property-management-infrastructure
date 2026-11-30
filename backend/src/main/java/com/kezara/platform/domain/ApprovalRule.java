package com.kezara.platform.domain;

import com.kezara.platform.domain.Enums.CleaningPayer;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "approval_rules")
@Getter
@Setter
@NoArgsConstructor
public class ApprovalRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "property_id", nullable = false, unique = true)
    private Property property;

    @Column(name = "auto_approve_limit", precision = 12, scale = 2)
    private BigDecimal autoApproveLimit;

    @Column(name = "emergency_preapproved", nullable = false)
    private boolean emergencyPreapproved = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "cleaning_payer", nullable = false, length = 20)
    private CleaningPayer cleaningPayer = CleaningPayer.TENANT;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    void onSave() {
        updatedAt = Instant.now();
    }
}
