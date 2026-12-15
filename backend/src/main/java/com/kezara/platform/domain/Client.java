package com.kezara.platform.domain;

import com.kezara.platform.domain.Enums.RentCollectionMethod;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "clients")
@Getter
@Setter
@NoArgsConstructor
public class Client {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "company_name", length = 160)
    private String companyName;

    @Column(name = "email", length = 180)
    private String email;

    @Column(name = "phone", nullable = false, length = 20)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(name = "rent_collection_method", length = 20)
    private RentCollectionMethod rentCollectionMethod;

    @Column(name = "paybill_or_till", length = 40)
    private String paybillOrTill;

    @Column(name = "account_format", length = 80)
    private String accountFormat;

    @Column(name = "client_type", nullable = false, length = 20)
    private String clientType = "LANDLORD";

    @Column(name = "source_lead_id")
    private Long sourceLeadId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "terminated_at")
    private Instant terminatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
