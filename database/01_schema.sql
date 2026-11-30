/* =====================================================================
   Kezara Property and Infrastructure Group - MVP schema (SQL Server)
   Run in SSMS against an empty database, e.g. KezaraDB.
   Safe to re-run: objects are created only if they do not exist.
   ===================================================================== */

IF DB_ID('KezaraDB') IS NULL
    CREATE DATABASE KezaraDB;
GO
USE KezaraDB;
GO

/* ---------- Staff users (admin dashboard logins) ---------- */
IF OBJECT_ID('dbo.users', 'U') IS NULL
CREATE TABLE dbo.users (
    id             BIGINT IDENTITY(1,1) CONSTRAINT PK_users PRIMARY KEY,
    full_name      NVARCHAR(120)  NOT NULL,
    email          NVARCHAR(180)  NOT NULL,
    password_hash  NVARCHAR(100)  NOT NULL,            -- BCrypt hash, never plain text
    role           VARCHAR(20)    NOT NULL,
    is_active      BIT            NOT NULL CONSTRAINT DF_users_active DEFAULT 1,
    created_at     DATETIME2(0)   NOT NULL CONSTRAINT DF_users_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT UQ_users_email UNIQUE (email),
    CONSTRAINT CK_users_role CHECK (role IN ('ADMIN','STAFF'))
);
GO

/* ---------- Leads: quote requests from the public website ---------- */
IF OBJECT_ID('dbo.leads', 'U') IS NULL
CREATE TABLE dbo.leads (
    id               BIGINT IDENTITY(1,1) CONSTRAINT PK_leads PRIMARY KEY,
    reference        VARCHAR(20)    NOT NULL,           -- e.g. QT-2026-000123 (shown to the customer)
    full_name        NVARCHAR(120)  NOT NULL,
    email            NVARCHAR(180)  NULL,
    phone            VARCHAR(20)    NOT NULL,           -- normalised to +2547XXXXXXXX
    client_type      VARCHAR(20)    NOT NULL,           -- LANDLORD, DEVELOPER, BUSINESS, OTHER
    division         VARCHAR(30)    NOT NULL,           -- PROPERTY_MANAGEMENT, FACILITIES, CONSTRUCTION
    service_type     NVARCHAR(100)  NULL,
    property_type    VARCHAR(20)    NULL,               -- RESIDENTIAL, COMMERCIAL, MIXED, LAND
    location         NVARCHAR(160)  NOT NULL,
    budget_range     VARCHAR(30)    NULL,
    message          NVARCHAR(2000) NULL,
    status           VARCHAR(20)    NOT NULL CONSTRAINT DF_leads_status DEFAULT 'NEW',
    assigned_to      BIGINT         NULL,
    consent_given    BIT            NOT NULL,           -- Data Protection Act: consent recorded
    consent_at       DATETIME2(0)   NOT NULL,
    created_at       DATETIME2(0)   NOT NULL CONSTRAINT DF_leads_created DEFAULT SYSUTCDATETIME(),
    updated_at       DATETIME2(0)   NOT NULL CONSTRAINT DF_leads_updated DEFAULT SYSUTCDATETIME(),
    CONSTRAINT UQ_leads_reference UNIQUE (reference),
    CONSTRAINT FK_leads_assigned FOREIGN KEY (assigned_to) REFERENCES dbo.users(id),
    CONSTRAINT CK_leads_status CHECK (status IN ('NEW','CONTACTED','SITE_VISIT','QUOTED','WON','LOST')),
    CONSTRAINT CK_leads_division CHECK (division IN ('PROPERTY_MANAGEMENT','FACILITIES','CONSTRUCTION')),
    CONSTRAINT CK_leads_client_type CHECK (client_type IN ('LANDLORD','DEVELOPER','BUSINESS','OTHER')),
    CONSTRAINT CK_leads_property_type CHECK (property_type IS NULL OR property_type IN ('RESIDENTIAL','COMMERCIAL','MIXED','LAND')),
    CONSTRAINT CK_leads_budget CHECK (budget_range IS NULL OR budget_range IN
        ('UNDER_500K','FROM_500K_TO_2M','FROM_2M_TO_10M','FROM_10M_TO_50M','OVER_50M','NOT_SURE'))
);
GO
CREATE INDEX IX_leads_status_created ON dbo.leads (status, created_at DESC);
GO

/* ---------- Service requests: repairs / maintenance from tenants & landlords ---------- */
IF OBJECT_ID('dbo.service_requests', 'U') IS NULL
CREATE TABLE dbo.service_requests (
    id               BIGINT IDENTITY(1,1) CONSTRAINT PK_service_requests PRIMARY KEY,
    reference        VARCHAR(20)    NOT NULL,           -- e.g. SR-2026-000045
    requester_name   NVARCHAR(120)  NOT NULL,
    phone            VARCHAR(20)    NOT NULL,
    email            NVARCHAR(180)  NULL,
    requester_role   VARCHAR(20)    NOT NULL,           -- TENANT, LANDLORD, CARETAKER, OTHER
    property_name    NVARCHAR(160)  NOT NULL,
    unit_number      NVARCHAR(30)   NULL,
    location         NVARCHAR(160)  NOT NULL,
    category         VARCHAR(20)    NOT NULL,           -- PLUMBING, ELECTRICAL, ...
    urgency          VARCHAR(20)    NOT NULL,           -- EMERGENCY, HIGH, ROUTINE
    description      NVARCHAR(2000) NOT NULL,
    status           VARCHAR(20)    NOT NULL CONSTRAINT DF_sr_status DEFAULT 'RECEIVED',
    assigned_to      BIGINT         NULL,
    consent_given    BIT            NOT NULL,
    consent_at       DATETIME2(0)   NOT NULL,
    created_at       DATETIME2(0)   NOT NULL CONSTRAINT DF_sr_created DEFAULT SYSUTCDATETIME(),
    updated_at       DATETIME2(0)   NOT NULL CONSTRAINT DF_sr_updated DEFAULT SYSUTCDATETIME(),
    completed_at     DATETIME2(0)   NULL,
    CONSTRAINT UQ_sr_reference UNIQUE (reference),
    CONSTRAINT FK_sr_assigned FOREIGN KEY (assigned_to) REFERENCES dbo.users(id),
    CONSTRAINT CK_sr_status CHECK (status IN ('RECEIVED','TRIAGED','ASSIGNED','IN_PROGRESS','COMPLETED','CANCELLED')),
    CONSTRAINT CK_sr_role CHECK (requester_role IN ('TENANT','LANDLORD','CARETAKER','OTHER')),
    CONSTRAINT CK_sr_category CHECK (category IN ('PLUMBING','ELECTRICAL','CARPENTRY','PAINTING','SECURITY','CLEANING','LIFT_GENERATOR','STRUCTURAL','OTHER')),
    CONSTRAINT CK_sr_urgency CHECK (urgency IN ('EMERGENCY','HIGH','ROUTINE'))
);
GO
CREATE INDEX IX_sr_status_urgency ON dbo.service_requests (status, urgency, created_at DESC);
GO

/* ---------- Audit trail: every status change, who and when ---------- */
IF OBJECT_ID('dbo.status_history', 'U') IS NULL
CREATE TABLE dbo.status_history (
    id            BIGINT IDENTITY(1,1) CONSTRAINT PK_status_history PRIMARY KEY,
    entity_type   VARCHAR(20)    NOT NULL,              -- LEAD or SERVICE_REQUEST
    entity_id     BIGINT         NOT NULL,
    from_status   VARCHAR(20)    NULL,
    to_status     VARCHAR(20)    NOT NULL,
    changed_by    BIGINT         NULL,                  -- NULL = system / public submission
    note          NVARCHAR(500)  NULL,
    changed_at    DATETIME2(0)   NOT NULL CONSTRAINT DF_sh_changed DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_sh_user FOREIGN KEY (changed_by) REFERENCES dbo.users(id),
    CONSTRAINT CK_sh_entity CHECK (entity_type IN ('LEAD','SERVICE_REQUEST'))
);
GO
CREATE INDEX IX_sh_entity ON dbo.status_history (entity_type, entity_id, changed_at);
GO

/* =====================================================================
   PHASE 2 TABLES (not used by the MVP API yet, created so the data model
   is ready: a won lead becomes a client, who owns properties and units).
   ===================================================================== */
IF OBJECT_ID('dbo.clients', 'U') IS NULL
CREATE TABLE dbo.clients (
    id            BIGINT IDENTITY(1,1) CONSTRAINT PK_clients PRIMARY KEY,
    full_name     NVARCHAR(120) NOT NULL,
    company_name  NVARCHAR(160) NULL,
    email         NVARCHAR(180) NULL,
    phone         VARCHAR(20)   NOT NULL,
    client_type   VARCHAR(20)   NOT NULL,
    source_lead_id BIGINT       NULL,
    created_at    DATETIME2(0)  NOT NULL CONSTRAINT DF_clients_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_clients_lead FOREIGN KEY (source_lead_id) REFERENCES dbo.leads(id)
);
GO

IF OBJECT_ID('dbo.properties', 'U') IS NULL
CREATE TABLE dbo.properties (
    id            BIGINT IDENTITY(1,1) CONSTRAINT PK_properties PRIMARY KEY,
    client_id     BIGINT        NOT NULL,
    name          NVARCHAR(160) NOT NULL,
    address       NVARCHAR(250) NOT NULL,
    county        NVARCHAR(60)  NOT NULL,
    segment       VARCHAR(20)   NOT NULL,               -- RESIDENTIAL / COMMERCIAL
    unit_count    INT           NOT NULL CONSTRAINT DF_prop_units DEFAULT 1,
    created_at    DATETIME2(0)  NOT NULL CONSTRAINT DF_prop_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_properties_client FOREIGN KEY (client_id) REFERENCES dbo.clients(id),
    CONSTRAINT CK_prop_segment CHECK (segment IN ('RESIDENTIAL','COMMERCIAL'))
);
GO
