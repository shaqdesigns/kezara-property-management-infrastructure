package com.kezara.platform.domain;

/** All enumerations in one place. Stored as strings in SQL Server (see CHECK constraints in database/01_schema.sql). */
public final class Enums {
    private Enums() {}

    public enum Role { ADMIN, STAFF, LANDLORD, TENANT }

    public enum PropertySegment { RESIDENTIAL, COMMERCIAL }

    public enum TenancyStatus { ACTIVE, ENDED }

    public enum TokenPurpose { INVITE, RESET }

    public enum Division { PROPERTY_MANAGEMENT, FACILITIES, CONSTRUCTION }

    public enum ClientType { LANDLORD, DEVELOPER, BUSINESS, OTHER }

    public enum PropertyType { RESIDENTIAL, COMMERCIAL, MIXED, LAND }

    public enum BudgetRange { UNDER_500K, FROM_500K_TO_2M, FROM_2M_TO_10M, FROM_10M_TO_50M, OVER_50M, NOT_SURE }

    public enum LeadStatus { NEW, CONTACTED, SITE_VISIT, QUOTED, WON, LOST }

    public enum RequesterRole { TENANT, LANDLORD, CARETAKER, OTHER }

    public enum RequestCategory {
        PLUMBING, ELECTRICAL, CARPENTRY, PAINTING, SECURITY, CLEANING, LIFT_GENERATOR, STRUCTURAL,
        INSTALLATION, APPLIANCE, PEST_CONTROL, ROOFING, GENERAL_REPAIR, OTHER
    }

    public enum Urgency { EMERGENCY, HIGH, ROUTINE }

    public enum RequestStatus {
        RECEIVED, TRIAGED, ASSIGNED, IN_PROGRESS, COMPLETED, CANCELLED,
        PENDING_LANDLORD, APPROVED, DECLINED, COMPANY_REVIEW, QUOTED, SCHEDULED, CLOSED
    }

    public enum CostBearer { LANDLORD, TENANT, COMPANY }

    public enum AttachmentStage { REPORT, BEFORE, AFTER }

    public enum TimeSlot { MORNING, AFTERNOON, EVENING }

    public enum BookingRecurrence { ONE_TIME, WEEKLY, FORTNIGHTLY }

    public enum BookingStatus { PENDING, CONFIRMED, IN_PROGRESS, COMPLETED, CANCELLED }

    public enum CleaningPayer { TENANT, LANDLORD }

    public enum PaymentMethod { CASH, MPESA }

    public enum PaymentStatus { PENDING, PAID }

    public enum RentCollectionMethod { PAYBILL, TILL, PHONE }

    public enum FeeType { PERCENTAGE, FLAT_PER_UNIT }

    public enum SubmissionStatus { SUBMITTED, CONFIRMED, REJECTED }

    public enum InvoiceStatus { UNPAID, PAID }

    public enum ProjectStatus { PLANNING, ACTIVE, ON_HOLD, COMPLETED, CANCELLED }

    public enum StageStatus { PENDING, IN_PROGRESS, COMPLETED }

    public enum CertificateStatus { ISSUED, PAID }

    public enum EntityType { LEAD, SERVICE_REQUEST }
}
