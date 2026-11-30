/* =====================================================================
   Least-privilege SQL login for the Spring Boot backend.
   1. Change the password below BEFORE running.
   2. Run in SSMS while connected as an admin (sa or Windows auth).
   The API must not connect as sa in production.
   ===================================================================== */
USE master;
GO
IF NOT EXISTS (SELECT 1 FROM sys.server_principals WHERE name = 'kezara_app')
    CREATE LOGIN kezara_app WITH PASSWORD = 'CHANGE-ME-Str0ng!Passw0rd', CHECK_POLICY = ON;
GO
USE KezaraDB;
GO
IF NOT EXISTS (SELECT 1 FROM sys.database_principals WHERE name = 'kezara_app')
    CREATE USER kezara_app FOR LOGIN kezara_app;
GO
ALTER ROLE db_datareader ADD MEMBER kezara_app;
ALTER ROLE db_datawriter ADD MEMBER kezara_app;
GO
