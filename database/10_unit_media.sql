/* =====================================================================
   Kezara Property and Infrastructure Group - Unit-level photos & videos
   Safe to re-run against KezaraDB.
   ===================================================================== */

USE KezaraDB;
GO

IF COL_LENGTH('dbo.property_media', 'unit_id') IS NULL
BEGIN
    ALTER TABLE dbo.property_media ADD unit_id BIGINT NULL;
    ALTER TABLE dbo.property_media ADD CONSTRAINT FK_pm_unit FOREIGN KEY (unit_id) REFERENCES dbo.units(id);
END
GO
CREATE INDEX IX_pm_unit ON dbo.property_media (unit_id, created_at);
GO
