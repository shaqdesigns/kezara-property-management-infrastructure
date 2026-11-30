/* =====================================================================
   Kezara Property and Infrastructure Group - Phase 3 schema migration
   Cleaning as a bookable service: service_catalog, cleaning_bookings,
   and per-property cleaning_payer rule.
   Safe to re-run against KezaraDB.
   ===================================================================== */

USE KezaraDB;
GO

/* ---------- 1. Service catalog (cleaning packages & pricing) ---------- */
IF OBJECT_ID('dbo.service_catalog', 'U') IS NULL
CREATE TABLE dbo.service_catalog (
    id                 BIGINT IDENTITY(1,1) CONSTRAINT PK_service_catalog PRIMARY KEY,
    code               VARCHAR(40)   NOT NULL,
    name               NVARCHAR(120) NOT NULL,
    description        NVARCHAR(500) NULL,
    base_price         DECIMAL(12,2) NOT NULL,
    price_per_bedroom  DECIMAL(12,2) NOT NULL CONSTRAINT DF_sc_per_bed DEFAULT 0,
    duration_minutes   INT           NOT NULL CONSTRAINT DF_sc_dur DEFAULT 120,
    is_active          BIT           NOT NULL CONSTRAINT DF_sc_active DEFAULT 1,
    created_at         DATETIME2(0)  NOT NULL CONSTRAINT DF_sc_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT UQ_sc_code UNIQUE (code)
);
GO

/* ---------- 2. Per-property cleaning payer agreement ---------- */
IF COL_LENGTH('dbo.approval_rules', 'cleaning_payer') IS NULL
BEGIN
    ALTER TABLE dbo.approval_rules ADD cleaning_payer VARCHAR(20) NOT NULL CONSTRAINT DF_ar_clean_payer DEFAULT 'TENANT';
    ALTER TABLE dbo.approval_rules ADD CONSTRAINT CK_ar_clean_payer CHECK (cleaning_payer IN ('TENANT','LANDLORD'));
END
GO

/* ---------- 3. Cleaning bookings ---------- */
IF OBJECT_ID('dbo.cleaning_bookings', 'U') IS NULL
CREATE TABLE dbo.cleaning_bookings (
    id              BIGINT IDENTITY(1,1) CONSTRAINT PK_cleaning_bookings PRIMARY KEY,
    reference       VARCHAR(20)   NOT NULL,
    service_id      BIGINT        NOT NULL,
    unit_id         BIGINT        NOT NULL,
    booked_by       BIGINT        NOT NULL,
    scheduled_date  DATE          NOT NULL,
    time_slot       VARCHAR(20)   NOT NULL,
    recurrence      VARCHAR(20)   NOT NULL CONSTRAINT DF_cb_rec DEFAULT 'ONE_TIME',
    quoted_price    DECIMAL(12,2) NOT NULL,
    payer           VARCHAR(20)   NOT NULL,
    payment_ref     VARCHAR(60)   NULL,
    status          VARCHAR(20)   NOT NULL CONSTRAINT DF_cb_status DEFAULT 'PENDING',
    cleaner_id      BIGINT        NULL,
    notes           NVARCHAR(500) NULL,
    created_at      DATETIME2(0)  NOT NULL CONSTRAINT DF_cb_created DEFAULT SYSUTCDATETIME(),
    updated_at      DATETIME2(0)  NOT NULL CONSTRAINT DF_cb_updated DEFAULT SYSUTCDATETIME(),
    CONSTRAINT UQ_cb_reference UNIQUE (reference),
    CONSTRAINT FK_cb_service FOREIGN KEY (service_id) REFERENCES dbo.service_catalog(id),
    CONSTRAINT FK_cb_unit FOREIGN KEY (unit_id) REFERENCES dbo.units(id),
    CONSTRAINT FK_cb_user FOREIGN KEY (booked_by) REFERENCES dbo.users(id),
    CONSTRAINT FK_cb_cleaner FOREIGN KEY (cleaner_id) REFERENCES dbo.vendors(id),
    CONSTRAINT CK_cb_slot CHECK (time_slot IN ('MORNING','AFTERNOON','EVENING')),
    CONSTRAINT CK_cb_rec CHECK (recurrence IN ('ONE_TIME','WEEKLY','FORTNIGHTLY')),
    CONSTRAINT CK_cb_payer CHECK (payer IN ('TENANT','LANDLORD')),
    CONSTRAINT CK_cb_status CHECK (status IN ('PENDING','CONFIRMED','IN_PROGRESS','COMPLETED','CANCELLED'))
);
GO
CREATE INDEX IX_cb_status_date ON dbo.cleaning_bookings (status, scheduled_date);
GO
CREATE INDEX IX_cb_user ON dbo.cleaning_bookings (booked_by, created_at DESC);
GO
