/* =====================================================================
   Kezara Property and Infrastructure Group - Phase 4 schema migration
   Client termination, property paybill & fee rules, leases, rent_charges,
   payment_submissions, immutable payments, statements, and fee_invoices.
   Safe to re-run against KezaraDB.
   ===================================================================== */

USE KezaraDB;
GO

/* ---------- 1. Client termination / active status ---------- */
IF COL_LENGTH('dbo.clients', 'is_active') IS NULL
    ALTER TABLE dbo.clients ADD is_active BIT NOT NULL CONSTRAINT DF_clients_active DEFAULT 1;
GO
IF COL_LENGTH('dbo.clients', 'terminated_at') IS NULL
    ALTER TABLE dbo.clients ADD terminated_at DATETIME2(0) NULL;
GO

/* ---------- 2. Landlord paybill / till on properties ---------- */
IF COL_LENGTH('dbo.properties', 'paybill_or_till') IS NULL
    ALTER TABLE dbo.properties ADD paybill_or_till VARCHAR(40) NULL;
GO
IF COL_LENGTH('dbo.properties', 'account_format') IS NULL
    ALTER TABLE dbo.properties ADD account_format NVARCHAR(60) NULL;
GO

/* ---------- 3. Management fee rules per property ---------- */
IF OBJECT_ID('dbo.fee_rules', 'U') IS NULL
CREATE TABLE dbo.fee_rules (
    id          BIGINT IDENTITY(1,1) CONSTRAINT PK_fee_rules PRIMARY KEY,
    property_id BIGINT        NOT NULL,
    fee_type    VARCHAR(20)   NOT NULL CONSTRAINT DF_fr_type DEFAULT 'PERCENTAGE',
    fee_value   DECIMAL(12,2) NOT NULL CONSTRAINT DF_fr_val DEFAULT 8.00,
    updated_at  DATETIME2(0)  NOT NULL CONSTRAINT DF_fr_updated DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_fr_property FOREIGN KEY (property_id) REFERENCES dbo.properties(id),
    CONSTRAINT UQ_fr_property UNIQUE (property_id),
    CONSTRAINT CK_fr_type CHECK (fee_type IN ('PERCENTAGE','FLAT_PER_UNIT'))
);
GO

/* ---------- 4. Leases (rent terms for a tenancy) ---------- */
IF OBJECT_ID('dbo.leases', 'U') IS NULL
CREATE TABLE dbo.leases (
    id             BIGINT IDENTITY(1,1) CONSTRAINT PK_leases PRIMARY KEY,
    tenancy_id     BIGINT        NOT NULL,
    monthly_rent   DECIMAL(12,2) NOT NULL,
    due_day        INT           NOT NULL CONSTRAINT DF_leases_due DEFAULT 5,
    deposit_amount DECIMAL(12,2) NULL,
    created_at     DATETIME2(0)  NOT NULL CONSTRAINT DF_leases_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_leases_tenancy FOREIGN KEY (tenancy_id) REFERENCES dbo.tenancies(id),
    CONSTRAINT UQ_leases_tenancy UNIQUE (tenancy_id)
);
GO

/* ---------- 5. Monthly rent charges (one row per lease per month) ---------- */
IF OBJECT_ID('dbo.rent_charges', 'U') IS NULL
CREATE TABLE dbo.rent_charges (
    id            BIGINT IDENTITY(1,1) CONSTRAINT PK_rent_charges PRIMARY KEY,
    lease_id      BIGINT        NOT NULL,
    billing_month VARCHAR(7)    NOT NULL, -- YYYY-MM
    amount_due    DECIMAL(12,2) NOT NULL,
    due_date      DATE          NOT NULL,
    created_at    DATETIME2(0)  NOT NULL CONSTRAINT DF_rc_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_rc_lease FOREIGN KEY (lease_id) REFERENCES dbo.leases(id),
    CONSTRAINT UQ_rc_lease_month UNIQUE (lease_id, billing_month)
);
GO

/* ---------- 6. Tenant M-Pesa payment submissions ---------- */
IF OBJECT_ID('dbo.payment_submissions', 'U') IS NULL
CREATE TABLE dbo.payment_submissions (
    id               BIGINT IDENTITY(1,1) CONSTRAINT PK_payment_submissions PRIMARY KEY,
    tenancy_id       BIGINT        NOT NULL,
    rent_charge_id   BIGINT        NULL,
    mpesa_code       VARCHAR(40)   NOT NULL,
    amount           DECIMAL(12,2) NOT NULL,
    paid_date        DATE          NOT NULL,
    notes            NVARCHAR(300) NULL,
    status           VARCHAR(20)   NOT NULL CONSTRAINT DF_ps_status DEFAULT 'SUBMITTED',
    reviewed_by      BIGINT        NULL,
    reviewed_at      DATETIME2(0)  NULL,
    rejection_reason NVARCHAR(300) NULL,
    created_at       DATETIME2(0)  NOT NULL CONSTRAINT DF_ps_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_ps_tenancy FOREIGN KEY (tenancy_id) REFERENCES dbo.tenancies(id),
    CONSTRAINT FK_ps_charge FOREIGN KEY (rent_charge_id) REFERENCES dbo.rent_charges(id),
    CONSTRAINT FK_ps_reviewer FOREIGN KEY (reviewed_by) REFERENCES dbo.users(id),
    CONSTRAINT CK_ps_status CHECK (status IN ('SUBMITTED','CONFIRMED','REJECTED'))
);
GO
CREATE INDEX IX_ps_tenancy_status ON dbo.payment_submissions (tenancy_id, status, created_at DESC);
GO

/* ---------- 7. Confirmed immutable payments ---------- */
IF OBJECT_ID('dbo.payments', 'U') IS NULL
CREATE TABLE dbo.payments (
    id             BIGINT IDENTITY(1,1) CONSTRAINT PK_payments PRIMARY KEY,
    submission_id  BIGINT        NOT NULL,
    tenancy_id     BIGINT        NOT NULL,
    rent_charge_id BIGINT        NULL,
    mpesa_code     VARCHAR(40)   NOT NULL,
    amount         DECIMAL(12,2) NOT NULL,
    paid_date      DATE          NOT NULL,
    confirmed_by   BIGINT        NOT NULL,
    confirmed_at   DATETIME2(0)  NOT NULL CONSTRAINT DF_pay_confirmed DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_pay_sub FOREIGN KEY (submission_id) REFERENCES dbo.payment_submissions(id),
    CONSTRAINT FK_pay_tenancy FOREIGN KEY (tenancy_id) REFERENCES dbo.tenancies(id),
    CONSTRAINT FK_pay_charge FOREIGN KEY (rent_charge_id) REFERENCES dbo.rent_charges(id),
    CONSTRAINT FK_pay_confirmer FOREIGN KEY (confirmed_by) REFERENCES dbo.users(id),
    CONSTRAINT UQ_pay_sub UNIQUE (submission_id),
    CONSTRAINT UQ_pay_mpesa UNIQUE (mpesa_code)
);
GO

/* ---------- 8. Monthly landlord statements & company fee invoices ---------- */
IF OBJECT_ID('dbo.statements', 'U') IS NULL
CREATE TABLE dbo.statements (
    id                     BIGINT IDENTITY(1,1) CONSTRAINT PK_statements PRIMARY KEY,
    property_id            BIGINT        NOT NULL,
    billing_month          VARCHAR(7)    NOT NULL,
    rent_collected         DECIMAL(12,2) NOT NULL,
    management_fee         DECIMAL(12,2) NOT NULL,
    maintenance_deductions DECIMAL(12,2) NOT NULL,
    net_to_landlord        DECIMAL(12,2) NOT NULL,
    generated_by           BIGINT        NULL,
    generated_at           DATETIME2(0)  NOT NULL CONSTRAINT DF_stmt_gen DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_stmt_prop FOREIGN KEY (property_id) REFERENCES dbo.properties(id),
    CONSTRAINT FK_stmt_user FOREIGN KEY (generated_by) REFERENCES dbo.users(id),
    CONSTRAINT UQ_stmt_prop_month UNIQUE (property_id, billing_month)
);
GO

IF OBJECT_ID('dbo.fee_invoices', 'U') IS NULL
CREATE TABLE dbo.fee_invoices (
    id            BIGINT IDENTITY(1,1) CONSTRAINT PK_fee_invoices PRIMARY KEY,
    statement_id  BIGINT        NOT NULL,
    reference     VARCHAR(20)   NOT NULL,
    property_id   BIGINT        NOT NULL,
    billing_month VARCHAR(7)    NOT NULL,
    amount        DECIMAL(12,2) NOT NULL,
    status        VARCHAR(20)   NOT NULL CONSTRAINT DF_fi_status DEFAULT 'UNPAID',
    paid_at       DATETIME2(0)  NULL,
    created_at    DATETIME2(0)  NOT NULL CONSTRAINT DF_fi_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_fi_stmt FOREIGN KEY (statement_id) REFERENCES dbo.statements(id),
    CONSTRAINT FK_fi_prop FOREIGN KEY (property_id) REFERENCES dbo.properties(id),
    CONSTRAINT UQ_fi_stmt UNIQUE (statement_id),
    CONSTRAINT UQ_fi_ref UNIQUE (reference),
    CONSTRAINT CK_fi_status CHECK (status IN ('UNPAID','PAID'))
);
GO
