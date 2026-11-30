/* =====================================================================
   Kezara Property and Infrastructure Group - Unit-level photos & videos
   ===================================================================== */

IF COL_LENGTH('dbo.property_media', 'unit_id') IS NULL
BEGIN
    ALTER TABLE dbo.property_media ADD unit_id BIGINT NULL;
    ALTER TABLE dbo.property_media ADD CONSTRAINT FK_pm_unit FOREIGN KEY (unit_id) REFERENCES dbo.units(id);
END
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'IX_pm_unit' AND object_id = OBJECT_ID('dbo.property_media'))
    CREATE INDEX IX_pm_unit ON dbo.property_media (unit_id, created_at);
