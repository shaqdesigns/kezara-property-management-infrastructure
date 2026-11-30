/* =====================================================================
   Kezara Property and Infrastructure Group - Phase 2 schema migration
   Full maintenance workflow: expanded categories & statuses, vendors,
   property approval rules, request attachments, quoting & scheduling.
   Safe to re-run against KezaraDB.
   ===================================================================== */

USE KezaraDB;
GO

/* ---------- 1. Expand service_requests categories and statuses ---------- */
IF EXISTS (SELECT 1 FROM sys.check_constraints WHERE name = 'CK_sr_category' AND parent_object_id = OBJECT_ID('dbo.service_requests'))
    ALTER TABLE dbo.service_requests DROP CONSTRAINT CK_sr_category;
GO
ALTER TABLE dbo.service_requests ADD CONSTRAINT CK_sr_category CHECK (category IN (
    'PLUMBING','ELECTRICAL','CARPENTRY','PAINTING','SECURITY','CLEANING',
    'LIFT_GENERATOR','STRUCTURAL','INSTALLATION','APPLIANCE','PEST_CONTROL',
    'ROOFING','GENERAL_REPAIR','OTHER'
));
GO

IF EXISTS (SELECT 1 FROM sys.check_constraints WHERE name = 'CK_sr_status' AND parent_object_id = OBJECT_ID('dbo.service_requests'))
    ALTER TABLE dbo.service_requests DROP CONSTRAINT CK_sr_status;
GO
ALTER TABLE dbo.service_requests ADD CONSTRAINT CK_sr_status CHECK (status IN (
    'RECEIVED','TRIAGED','ASSIGNED','IN_PROGRESS','COMPLETED','CANCELLED',
    'PENDING_LANDLORD','APPROVED','DECLINED','COMPANY_REVIEW','QUOTED','SCHEDULED','CLOSED'
));
GO

/* ---------- 2. Vendors / technicians ---------- */
IF OBJECT_ID('dbo.vendors', 'U') IS NULL
CREATE TABLE dbo.vendors (
    id            BIGINT IDENTITY(1,1) CONSTRAINT PK_vendors PRIMARY KEY,
    full_name     NVARCHAR(120) NOT NULL,
    company_name  NVARCHAR(160) NULL,
    trade         VARCHAR(30)   NOT NULL,
    phone         VARCHAR(20)   NOT NULL,
    email         NVARCHAR(180) NULL,
    is_active     BIT           NOT NULL CONSTRAINT DF_vendors_active DEFAULT 1,
    notes         NVARCHAR(500) NULL,
    created_at    DATETIME2(0)  NOT NULL CONSTRAINT DF_vendors_created DEFAULT SYSUTCDATETIME()
);
GO

/* ---------- 3. Per-property landlord approval rules ---------- */
IF OBJECT_ID('dbo.approval_rules', 'U') IS NULL
CREATE TABLE dbo.approval_rules (
    id                     BIGINT IDENTITY(1,1) CONSTRAINT PK_approval_rules PRIMARY KEY,
    property_id            BIGINT        NOT NULL,
    auto_approve_limit     DECIMAL(12,2) NULL,
    emergency_preapproved  BIT           NOT NULL CONSTRAINT DF_ar_emergency DEFAULT 1,
    updated_by             BIGINT        NULL,
    updated_at             DATETIME2(0)  NOT NULL CONSTRAINT DF_ar_updated DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_ar_property FOREIGN KEY (property_id) REFERENCES dbo.properties(id),
    CONSTRAINT FK_ar_user FOREIGN KEY (updated_by) REFERENCES dbo.users(id),
    CONSTRAINT UQ_ar_property UNIQUE (property_id)
);
GO

/* ---------- 4. Extend service_requests for approval, quoting & scheduling ---------- */
IF COL_LENGTH('dbo.service_requests', 'sub_type') IS NULL
    ALTER TABLE dbo.service_requests ADD sub_type NVARCHAR(60) NULL;
GO
IF COL_LENGTH('dbo.service_requests', 'approved_by') IS NULL
BEGIN
    ALTER TABLE dbo.service_requests ADD approved_by BIGINT NULL;
    ALTER TABLE dbo.service_requests ADD CONSTRAINT FK_sr_approved_by FOREIGN KEY (approved_by) REFERENCES dbo.users(id);
END
GO
IF COL_LENGTH('dbo.service_requests', 'approved_at') IS NULL
    ALTER TABLE dbo.service_requests ADD approved_at DATETIME2(0) NULL;
GO
IF COL_LENGTH('dbo.service_requests', 'approval_limit') IS NULL
    ALTER TABLE dbo.service_requests ADD approval_limit DECIMAL(12,2) NULL;
GO
IF COL_LENGTH('dbo.service_requests', 'decline_reason') IS NULL
    ALTER TABLE dbo.service_requests ADD decline_reason NVARCHAR(500) NULL;
GO
IF COL_LENGTH('dbo.service_requests', 'cost_bearer') IS NULL
BEGIN
    ALTER TABLE dbo.service_requests ADD cost_bearer VARCHAR(20) NULL;
    ALTER TABLE dbo.service_requests ADD CONSTRAINT CK_sr_cost_bearer CHECK (cost_bearer IS NULL OR cost_bearer IN ('LANDLORD','TENANT','COMPANY'));
END
GO
IF COL_LENGTH('dbo.service_requests', 'quoted_amount') IS NULL
    ALTER TABLE dbo.service_requests ADD quoted_amount DECIMAL(12,2) NULL;
GO
IF COL_LENGTH('dbo.service_requests', 'final_cost') IS NULL
    ALTER TABLE dbo.service_requests ADD final_cost DECIMAL(12,2) NULL;
GO
IF COL_LENGTH('dbo.service_requests', 'scheduled_at') IS NULL
    ALTER TABLE dbo.service_requests ADD scheduled_at DATETIME2(0) NULL;
GO
IF COL_LENGTH('dbo.service_requests', 'vendor_id') IS NULL
BEGIN
    ALTER TABLE dbo.service_requests ADD vendor_id BIGINT NULL;
    ALTER TABLE dbo.service_requests ADD CONSTRAINT FK_sr_vendor FOREIGN KEY (vendor_id) REFERENCES dbo.vendors(id);
END
GO
IF COL_LENGTH('dbo.service_requests', 'reminder_sent_at') IS NULL
    ALTER TABLE dbo.service_requests ADD reminder_sent_at DATETIME2(0) NULL;
GO
IF COL_LENGTH('dbo.service_requests', 'escalated_at') IS NULL
    ALTER TABLE dbo.service_requests ADD escalated_at DATETIME2(0) NULL;
GO
IF COL_LENGTH('dbo.service_requests', 'completion_notes') IS NULL
    ALTER TABLE dbo.service_requests ADD completion_notes NVARCHAR(1000) NULL;
GO

/* ---------- 5. Photo/video attachments metadata ---------- */
IF OBJECT_ID('dbo.request_attachments', 'U') IS NULL
CREATE TABLE dbo.request_attachments (
    id            BIGINT IDENTITY(1,1) CONSTRAINT PK_request_attachments PRIMARY KEY,
    request_id    BIGINT        NOT NULL,
    uploaded_by   BIGINT        NULL,
    stage         VARCHAR(20)   NOT NULL CONSTRAINT DF_ra_stage DEFAULT 'REPORT',
    file_name     NVARCHAR(180) NOT NULL,
    content_type  VARCHAR(80)   NOT NULL,
    file_size     BIGINT        NOT NULL,
    storage_key   NVARCHAR(260) NOT NULL,
    created_at    DATETIME2(0)  NOT NULL CONSTRAINT DF_ra_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_ra_request FOREIGN KEY (request_id) REFERENCES dbo.service_requests(id),
    CONSTRAINT FK_ra_user FOREIGN KEY (uploaded_by) REFERENCES dbo.users(id),
    CONSTRAINT CK_ra_stage CHECK (stage IN ('REPORT','BEFORE','AFTER'))
);
GO
CREATE INDEX IX_ra_request ON dbo.request_attachments (request_id, created_at);
GO
