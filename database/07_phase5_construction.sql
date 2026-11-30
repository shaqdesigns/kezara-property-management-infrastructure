/* =====================================================================
   Kezara Property and Infrastructure Group - Phase 5 schema migration
   Construction projects: projects, stages, budget_lines, site_updates,
   project_subcontractors, and payment_certificates.
   Safe to re-run against KezaraDB.
   ===================================================================== */

USE KezaraDB;
GO

/* ---------- 1. Construction projects ---------- */
IF OBJECT_ID('dbo.projects', 'U') IS NULL
CREATE TABLE dbo.projects (
    id              BIGINT IDENTITY(1,1) CONSTRAINT PK_projects PRIMARY KEY,
    reference       VARCHAR(20)    NOT NULL,
    client_id       BIGINT         NOT NULL,
    source_lead_id  BIGINT         NULL,
    name            NVARCHAR(160)  NOT NULL,
    location        NVARCHAR(160)  NOT NULL,
    description     NVARCHAR(2000) NULL,
    contract_value  DECIMAL(14,2)  NOT NULL CONSTRAINT DF_proj_val DEFAULT 0,
    contingency_pct DECIMAL(5,2)   NOT NULL CONSTRAINT DF_proj_cont DEFAULT 10.00,
    status          VARCHAR(20)    NOT NULL CONSTRAINT DF_proj_status DEFAULT 'PLANNING',
    start_date      DATE           NULL,
    target_end_date DATE           NULL,
    site_manager_id BIGINT         NULL,
    created_at      DATETIME2(0)   NOT NULL CONSTRAINT DF_proj_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT UQ_proj_ref UNIQUE (reference),
    CONSTRAINT FK_proj_client FOREIGN KEY (client_id) REFERENCES dbo.clients(id),
    CONSTRAINT FK_proj_lead FOREIGN KEY (source_lead_id) REFERENCES dbo.leads(id),
    CONSTRAINT FK_proj_mgr FOREIGN KEY (site_manager_id) REFERENCES dbo.users(id),
    CONSTRAINT CK_proj_status CHECK (status IN ('PLANNING','ACTIVE','ON_HOLD','COMPLETED','CANCELLED'))
);
GO

/* ---------- 2. Project stages (milestones) ---------- */
IF OBJECT_ID('dbo.project_stages', 'U') IS NULL
CREATE TABLE dbo.project_stages (
    id           BIGINT IDENTITY(1,1) CONSTRAINT PK_project_stages PRIMARY KEY,
    project_id   BIGINT        NOT NULL,
    name         NVARCHAR(120) NOT NULL,
    sort_order   INT           NOT NULL CONSTRAINT DF_ps_order DEFAULT 1,
    status       VARCHAR(20)   NOT NULL CONSTRAINT DF_stage_status DEFAULT 'PENDING',
    target_date  DATE          NULL,
    completed_at DATETIME2(0)  NULL,
    CONSTRAINT FK_stage_proj FOREIGN KEY (project_id) REFERENCES dbo.projects(id),
    CONSTRAINT CK_stage_status CHECK (status IN ('PENDING','IN_PROGRESS','COMPLETED'))
);
GO

/* ---------- 3. Budget lines ---------- */
IF OBJECT_ID('dbo.budget_lines', 'U') IS NULL
CREATE TABLE dbo.budget_lines (
    id               BIGINT IDENTITY(1,1) CONSTRAINT PK_budget_lines PRIMARY KEY,
    project_id       BIGINT        NOT NULL,
    category         NVARCHAR(80)  NOT NULL,
    description      NVARCHAR(200) NOT NULL,
    estimated_amount DECIMAL(14,2) NOT NULL,
    actual_amount    DECIMAL(14,2) NOT NULL CONSTRAINT DF_bl_actual DEFAULT 0,
    CONSTRAINT FK_bl_proj FOREIGN KEY (project_id) REFERENCES dbo.projects(id)
);
GO

/* ---------- 4. Site updates (progress notes & photo links) ---------- */
IF OBJECT_ID('dbo.site_updates', 'U') IS NULL
CREATE TABLE dbo.site_updates (
    id         BIGINT IDENTITY(1,1) CONSTRAINT PK_site_updates PRIMARY KEY,
    project_id BIGINT         NOT NULL,
    stage_id   BIGINT         NULL,
    author_id  BIGINT         NULL,
    title      NVARCHAR(140)  NOT NULL,
    notes      NVARCHAR(2000) NOT NULL,
    photo_url  NVARCHAR(300)  NULL,
    created_at DATETIME2(0)   NOT NULL CONSTRAINT DF_su_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_su_proj FOREIGN KEY (project_id) REFERENCES dbo.projects(id),
    CONSTRAINT FK_su_stage FOREIGN KEY (stage_id) REFERENCES dbo.project_stages(id),
    CONSTRAINT FK_su_author FOREIGN KEY (author_id) REFERENCES dbo.users(id)
);
GO

/* ---------- 5. Project subcontractors ---------- */
IF OBJECT_ID('dbo.project_subcontractors', 'U') IS NULL
CREATE TABLE dbo.project_subcontractors (
    id              BIGINT IDENTITY(1,1) CONSTRAINT PK_project_subcontractors PRIMARY KEY,
    project_id      BIGINT        NOT NULL,
    vendor_id       BIGINT        NULL,
    company_or_name NVARCHAR(140) NOT NULL,
    trade           NVARCHAR(60)  NOT NULL,
    phone           VARCHAR(20)   NULL,
    agreed_amount   DECIMAL(14,2) NULL,
    CONSTRAINT FK_sub_proj FOREIGN KEY (project_id) REFERENCES dbo.projects(id),
    CONSTRAINT FK_sub_vendor FOREIGN KEY (vendor_id) REFERENCES dbo.vendors(id)
);
GO

/* ---------- 6. Staged payment certificates ---------- */
IF OBJECT_ID('dbo.payment_certificates', 'U') IS NULL
CREATE TABLE dbo.payment_certificates (
    id         BIGINT IDENTITY(1,1) CONSTRAINT PK_payment_certificates PRIMARY KEY,
    project_id BIGINT        NOT NULL,
    stage_id   BIGINT        NULL,
    reference  VARCHAR(20)   NOT NULL,
    title      NVARCHAR(140) NOT NULL,
    amount     DECIMAL(14,2) NOT NULL,
    status     VARCHAR(20)   NOT NULL CONSTRAINT DF_pc_status DEFAULT 'ISSUED',
    issued_at  DATETIME2(0)  NOT NULL CONSTRAINT DF_pc_issued DEFAULT SYSUTCDATETIME(),
    paid_at    DATETIME2(0)  NULL,
    CONSTRAINT FK_pc_proj FOREIGN KEY (project_id) REFERENCES dbo.projects(id),
    CONSTRAINT FK_pc_stage FOREIGN KEY (stage_id) REFERENCES dbo.project_stages(id),
    CONSTRAINT UQ_pc_ref UNIQUE (reference),
    CONSTRAINT CK_pc_status CHECK (status IN ('ISSUED','PAID'))
);
GO
