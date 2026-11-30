package com.kezara.platform.domain;

import com.kezara.platform.domain.Enums.PropertySegment;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "properties")
@Getter
@Setter
@NoArgsConstructor
public class Property {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "address", nullable = false, length = 250)
    private String address;

    @Column(name = "county", nullable = false, length = 60)
    private String county;

    @Enumerated(EnumType.STRING)
    @Column(name = "segment", nullable = false, length = 20)
    private PropertySegment segment = PropertySegment.RESIDENTIAL;

    @Column(name = "unit_count", nullable = false)
    private int unitCount = 1;

    @Column(name = "paybill_or_till", length = 40)
    private String paybillOrTill;

    @Column(name = "account_format", length = 60)
    private String accountFormat;

    @Column(name = "listing_confirmed", nullable = false)
    private boolean listingConfirmed = false;

    @Column(name = "listing_confirmed_at")
    private Instant listingConfirmedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "listing_confirmed_by")
    private User listingConfirmedBy;

    @Column(name = "latitude", precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
