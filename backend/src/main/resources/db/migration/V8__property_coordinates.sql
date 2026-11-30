/* =====================================================================
   Kezara Property and Infrastructure Group - Property map coordinates
   ===================================================================== */

IF COL_LENGTH('dbo.properties', 'latitude') IS NULL
    ALTER TABLE dbo.properties ADD latitude DECIMAL(9,6) NULL;
IF COL_LENGTH('dbo.properties', 'longitude') IS NULL
    ALTER TABLE dbo.properties ADD longitude DECIMAL(9,6) NULL;
