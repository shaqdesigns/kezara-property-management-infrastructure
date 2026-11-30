/* =====================================================================
   Kezara Property and Infrastructure Group - Phase 1 schema migration
   Accounts (landlord, tenant), password tokens, units, tenancies,
   and unit linking on service_requests.
   Safe to re-run against KezaraDB.
   ===================================================================== */

USE KezaraDB;
GO

/* ---------- 1. Extend dbo.users for LANDLORD / TENANT & security ---------- */
IF EXISTS (SELECT 1 FROM sys.check_constraints WHERE name = 'CK_users_role' AND parent_object_id = OBJECT_ID('dbo.users'))
    ALTER TABLE dbo.users DROP CONSTRAINT CK_users_role;
GO
ALTER TABLE dbo.users ADD CONSTRAINT CK_users_role
    CHECK (role IN ('ADMIN','STAFF','LANDLORD','TENANT'));
GO

IF COL_LENGTH('dbo.users', 'phone') IS NULL
    ALTER TABLE dbo.users ADD phone VARCHAR(20) NULL;
GO
IF COL_LENGTH('dbo.users', 'failed_login_attempts') IS NULL
    ALTER TABLE dbo.users ADD failed_login_attempts INT NOT NULL CONSTRAINT DF_users_failed DEFAULT 0;
GO
IF COL_LENGTH('dbo.users', 'locked_until') IS NULL
    ALTER TABLE dbo.users ADD locked_until DATETIME2(0) NULL;
GO
IF COL_LENGTH('dbo.users', 'created_by') IS NULL
BEGIN
    ALTER TABLE dbo.users ADD created_by BIGINT NULL;
    ALTER TABLE dbo.users ADD CONSTRAINT FK_users_created_by FOREIGN KEY (created_by) REFERENCES dbo.users(id);
END
GO
IF COL_LENGTH('dbo.users', 'privacy_consent_at') IS NULL
    ALTER TABLE dbo.users ADD privacy_consent_at DATETIME2(0) NULL;
GO

/* ---------- 2. Link dbo.clients (property owners) to a login user ---------- */
IF COL_LENGTH('dbo.clients', 'user_id') IS NULL
BEGIN
    ALTER TABLE dbo.clients ADD user_id BIGINT NULL;
    ALTER TABLE dbo.clients ADD CONSTRAINT FK_clients_user FOREIGN KEY (user_id) REFERENCES dbo.users(id);
END
GO

/* ---------- 3. Units within managed properties ---------- */
IF OBJECT_ID('dbo.units', 'U') IS NULL
CREATE TABLE dbo.units (
    id            BIGINT IDENTITY(1,1) CONSTRAINT PK_units PRIMARY KEY,
    property_id   BIGINT         NOT NULL,
    unit_number   NVARCHAR(30)   NOT NULL,
    floor_label   NVARCHAR(40)   NULL,
    unit_type     NVARCHAR(40)   NULL,
    monthly_rent  DECIMAL(12,2)  NULL,
    is_active     BIT            NOT NULL CONSTRAINT DF_units_active DEFAULT 1,
    created_at    DATETIME2(0)   NOT NULL CONSTRAINT DF_units_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_units_property FOREIGN KEY (property_id) REFERENCES dbo.properties(id),
    CONSTRAINT UQ_units_prop_num UNIQUE (property_id, unit_number)
);
GO
CREATE INDEX IX_units_property ON dbo.units (property_id, is_active);
GO

/* ---------- 4. Tenancies (links a TENANT user to a unit) ---------- */
IF OBJECT_ID('dbo.tenancies', 'U') IS NULL
CREATE TABLE dbo.tenancies (
    id              BIGINT IDENTITY(1,1) CONSTRAINT PK_tenancies PRIMARY KEY,
    unit_id         BIGINT        NOT NULL,
    tenant_user_id  BIGINT        NOT NULL,
    start_date      DATE          NOT NULL,
    end_date        DATE          NULL,
    status          VARCHAR(20)   NOT NULL CONSTRAINT DF_tenancies_status DEFAULT 'ACTIVE',
    created_by      BIGINT        NULL,
    created_at      DATETIME2(0)  NOT NULL CONSTRAINT DF_tenancies_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_tenancies_unit FOREIGN KEY (unit_id) REFERENCES dbo.units(id),
    CONSTRAINT FK_tenancies_tenant FOREIGN KEY (tenant_user_id) REFERENCES dbo.users(id),
    CONSTRAINT FK_tenancies_created_by FOREIGN KEY (created_by) REFERENCES dbo.users(id),
    CONSTRAINT CK_tenancies_status CHECK (status IN ('ACTIVE','ENDED'))
);
GO
CREATE INDEX IX_tenancies_tenant ON dbo.tenancies (tenant_user_id, status);
GO
CREATE INDEX IX_tenancies_unit ON dbo.tenancies (unit_id, status);
GO

/* ---------- 5. One-time set-password / reset tokens (hashed only) ---------- */
IF OBJECT_ID('dbo.password_tokens', 'U') IS NULL
CREATE TABLE dbo.password_tokens (
    id          BIGINT IDENTITY(1,1) CONSTRAINT PK_password_tokens PRIMARY KEY,
    user_id     BIGINT        NOT NULL,
    token_hash  VARCHAR(64)   NOT NULL,
    purpose     VARCHAR(20)   NOT NULL,
    expires_at  DATETIME2(0)  NOT NULL,
    used_at     DATETIME2(0)  NULL,
    created_by  BIGINT        NULL,
    created_at  DATETIME2(0)  NOT NULL CONSTRAINT DF_pt_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_pt_user FOREIGN KEY (user_id) REFERENCES dbo.users(id),
    CONSTRAINT FK_pt_created_by FOREIGN KEY (created_by) REFERENCES dbo.users(id),
    CONSTRAINT UQ_pt_hash UNIQUE (token_hash),
    CONSTRAINT CK_pt_purpose CHECK (purpose IN ('INVITE','RESET'))
);
GO
CREATE INDEX IX_pt_user_purpose ON dbo.password_tokens (user_id, purpose, used_at);
GO

/* ---------- 6. Link service_requests to unit & submitting user ---------- */
IF COL_LENGTH('dbo.service_requests', 'unit_id') IS NULL
BEGIN
    ALTER TABLE dbo.service_requests ADD unit_id BIGINT NULL;
    ALTER TABLE dbo.service_requests ADD CONSTRAINT FK_sr_unit FOREIGN KEY (unit_id) REFERENCES dbo.units(id);
END
GO
IF COL_LENGTH('dbo.service_requests', 'submitted_by_user_id') IS NULL
BEGIN
    ALTER TABLE dbo.service_requests ADD submitted_by_user_id BIGINT NULL;
    ALTER TABLE dbo.service_requests ADD CONSTRAINT FK_sr_submitted_by FOREIGN KEY (submitted_by_user_id) REFERENCES dbo.users(id);
END
GO
