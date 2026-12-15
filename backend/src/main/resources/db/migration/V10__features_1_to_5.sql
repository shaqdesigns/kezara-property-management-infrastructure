/* =====================================================================
   Kezara Property and Infrastructure Group - Features 1 to 5 additions
   ===================================================================== */

IF COL_LENGTH('dbo.cleaning_bookings', 'payment_method') IS NULL
    ALTER TABLE dbo.cleaning_bookings ADD payment_method NVARCHAR(20) NOT NULL
        CONSTRAINT DF_cleaning_bookings_payment_method DEFAULT 'CASH';

IF COL_LENGTH('dbo.cleaning_bookings', 'payment_status') IS NULL
    ALTER TABLE dbo.cleaning_bookings ADD payment_status NVARCHAR(20) NOT NULL
        CONSTRAINT DF_cleaning_bookings_payment_status DEFAULT 'PENDING';

IF COL_LENGTH('dbo.clients', 'rent_collection_method') IS NULL
    ALTER TABLE dbo.clients ADD rent_collection_method NVARCHAR(20) NULL;

IF COL_LENGTH('dbo.clients', 'paybill_or_till') IS NULL
    ALTER TABLE dbo.clients ADD paybill_or_till NVARCHAR(40) NULL;

IF COL_LENGTH('dbo.clients', 'account_format') IS NULL
    ALTER TABLE dbo.clients ADD account_format NVARCHAR(80) NULL;
