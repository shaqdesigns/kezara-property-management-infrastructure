/* =====================================================================
   Kezara Property and Infrastructure Group - House Hunting & Property Media
   Safe to re-run against KezaraDB.
   ===================================================================== */

USE KezaraDB;
GO

/* ---------- 1. Landlord confirmation on properties ---------- */
IF COL_LENGTH('dbo.properties', 'listing_confirmed') IS NULL
    ALTER TABLE dbo.properties ADD listing_confirmed BIT NOT NULL CONSTRAINT DF_prop_confirmed DEFAULT 0;
GO
IF COL_LENGTH('dbo.properties', 'listing_confirmed_at') IS NULL
    ALTER TABLE dbo.properties ADD listing_confirmed_at DATETIME2(0) NULL;
GO
IF COL_LENGTH('dbo.properties', 'listing_confirmed_by') IS NULL
BEGIN
    ALTER TABLE dbo.properties ADD listing_confirmed_by BIGINT NULL;
    ALTER TABLE dbo.properties ADD CONSTRAINT FK_prop_confirmed_by FOREIGN KEY (listing_confirmed_by) REFERENCES dbo.users(id);
END
GO

/* ---------- 2. Unit house-hunting visibility toggle ---------- */
IF COL_LENGTH('dbo.units', 'listed_for_rent') IS NULL
    ALTER TABLE dbo.units ADD listed_for_rent BIT NOT NULL CONSTRAINT DF_units_listed DEFAULT 1;
GO

/* ---------- 3. Property photos & videos ---------- */
IF OBJECT_ID('dbo.property_media', 'U') IS NULL
CREATE TABLE dbo.property_media (
    id           BIGINT IDENTITY(1,1) CONSTRAINT PK_property_media PRIMARY KEY,
    property_id  BIGINT        NOT NULL,
    uploaded_by  BIGINT        NULL,
    media_type   VARCHAR(20)   NOT NULL,
    file_name    NVARCHAR(180) NOT NULL,
    content_type VARCHAR(80)   NOT NULL,
    file_size    BIGINT        NOT NULL,
    storage_key  NVARCHAR(260) NOT NULL,
    caption      NVARCHAR(200) NULL,
    created_at   DATETIME2(0)  NOT NULL CONSTRAINT DF_pm_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT FK_pm_property FOREIGN KEY (property_id) REFERENCES dbo.properties(id),
    CONSTRAINT FK_pm_user FOREIGN KEY (uploaded_by) REFERENCES dbo.users(id),
    CONSTRAINT CK_pm_type CHECK (media_type IN ('IMAGE','VIDEO'))
);
GO
CREATE INDEX IX_pm_property ON dbo.property_media (property_id, created_at);
GO
