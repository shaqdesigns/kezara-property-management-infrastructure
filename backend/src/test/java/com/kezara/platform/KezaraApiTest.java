package com.kezara.platform;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end API checks against an in-memory H2 database (no SQL Server needed). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class KezaraApiTest {

    private static final String KEY = "test-key";

    private static final String LEAD = """
            {"fullName":"Jane Wanjiku","email":"jane@example.com","phone":"0712 345 678",
             "clientType":"LANDLORD","division":"PROPERTY_MANAGEMENT","propertyType":"RESIDENTIAL",
             "location":"Kilimani, Nairobi","budgetRange":"NOT_SURE","message":"12 units","consent":true}
            """;

    private static final String REQUEST = """
            {"requesterName":"Peter Otieno","phone":"+254701234567","requesterRole":"TENANT",
             "propertyName":"Acacia Court","unitNumber":"B4","location":"Westlands","category":"PLUMBING",
             "urgency":"EMERGENCY","description":"Burst pipe in the kitchen","consent":true}
            """;

    @Autowired
    MockMvc mvc;

    @Test
    void publicEndpointsRequireTheApiKey() throws Exception {
        mvc.perform(post("/api/v1/public/leads").contentType(MediaType.APPLICATION_JSON).content(LEAD))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminEndpointsRequireSignIn() throws Exception {
        mvc.perform(get("/api/v1/admin/leads")).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@kezara.test\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidInputReturnsFieldErrors() throws Exception {
        String bad = LEAD.replace("0712 345 678", "12345");
        mvc.perform(post("/api/v1/public/leads").header("X-Public-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(bad))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.phone").exists());
    }

    @Test
    void consentIsRequired() throws Exception {
        String noConsent = LEAD.replace("\"consent\":true", "\"consent\":false");
        mvc.perform(post("/api/v1/public/leads").header("X-Public-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(noConsent))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.consent").exists());
    }

    @Test
    void honeypotSubmissionsAreAcceptedButNotStored() throws Exception {
        String bot = LEAD.replace("\"consent\":true", "\"consent\":true,\"website\":\"http://spam.example\"");
        mvc.perform(post("/api/v1/public/leads").header("X-Public-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(bot))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value("QT-RECEIVED"));
    }

    @Test
    void quoteFlowFromWebsiteToAdminList() throws Exception {
        String body = mvc.perform(post("/api/v1/public/leads").header("X-Public-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(LEAD))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String reference = JsonPath.read(body, "$.reference");

        mvc.perform(get("/api/v1/admin/leads").header("Authorization", "Bearer " + login()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.reference=='" + reference + "')]").isNotEmpty());
    }

    @Test
    void leadStatusFollowsTheAllowedFlow() throws Exception {
        String created = mvc.perform(post("/api/v1/public/leads").header("X-Public-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(LEAD))
                .andReturn().getResponse().getContentAsString();
        String reference = JsonPath.read(created, "$.reference");
        String auth = "Bearer " + login();

        String list = mvc.perform(get("/api/v1/admin/leads").param("q", reference).header("Authorization", auth))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(list, "$.items[0].id");

        // NEW -> WON is not allowed
        mvc.perform(patch("/api/v1/admin/leads/" + id + "/status").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"WON\"}"))
                .andExpect(status().isConflict());

        // NEW -> CONTACTED is allowed and leaves a history entry
        mvc.perform(patch("/api/v1/admin/leads/" + id + "/status").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CONTACTED\",\"note\":\"Called, site visit Friday\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONTACTED"));

        mvc.perform(get("/api/v1/admin/leads/" + id).header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history.length()").value(2));
    }

    @Test
    void trackingNeedsTheMatchingPhone() throws Exception {
        String created = mvc.perform(post("/api/v1/public/requests").header("X-Public-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String reference = JsonPath.read(created, "$.reference");

        mvc.perform(get("/api/v1/public/requests/" + reference).param("phone", "0701 234 567")
                        .header("X-Public-Key", KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"));

        mvc.perform(get("/api/v1/public/requests/" + reference).param("phone", "0799999999")
                        .header("X-Public-Key", KEY))
                .andExpect(status().isNotFound());
    }

    @Test
    void onlyAdminsCanCreateStaff() throws Exception {
        String adminAuth = "Bearer " + login();
        String newStaff = "{\"fullName\":\"Sam Staff\",\"email\":\"sam@kezara.test\",\"password\":\"a-long-password-1\",\"role\":\"STAFF\"}";

        mvc.perform(post("/api/v1/admin/users").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(newStaff))
                .andExpect(status().isCreated());

        String staffToken = JsonPath.read(mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"sam@kezara.test\",\"password\":\"a-long-password-1\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.token");

        String another = newStaff.replace("sam@", "sue@");
        mvc.perform(post("/api/v1/admin/users").header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON).content(another))
                .andExpect(status().isForbidden());
    }

    @Test
    void phase1OnboardingInviteSetPasswordAndPortalScoping() throws Exception {
        String testIp = "10.0.0.99";
        String adminAuth = "Bearer " + loginAs("admin@kezara.test", "ChangeMe-12345", testIp);

        // 1. Admin creates Landlord A & Landlord B with login invites
        String clientAResp = mvc.perform(post("/api/v1/admin/clients").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Landlord Alpha\",\"email\":\"alpha@kezara.test\",\"phone\":\"0712111222\",\"createLogin\":true}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number clientAId = JsonPath.read(clientAResp, "$.id");
        String landlordAToken = JsonPath.read(clientAResp, "$.inviteToken");

        String clientBResp = mvc.perform(post("/api/v1/admin/clients").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Landlord Beta\",\"email\":\"beta@kezara.test\",\"phone\":\"0712333444\",\"createLogin\":true}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String landlordBToken = JsonPath.read(clientBResp, "$.inviteToken");

        // 2. First-time set-password requires privacy consent; token is single-use
        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + landlordAToken + "\",\"newPassword\":\"LandlordPass-123\",\"consent\":false}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + landlordAToken + "\",\"newPassword\":\"LandlordPass-123\",\"consent\":true}"))
                .andExpect(status().isOk());

        // Reusing the same token fails
        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + landlordAToken + "\",\"newPassword\":\"LandlordPass-123\",\"consent\":true}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + landlordBToken + "\",\"newPassword\":\"LandlordPass-123\",\"consent\":true}"))
                .andExpect(status().isOk());

        // 3. Admin creates property + CSV imports units for Landlord A
        String propResp = mvc.perform(post("/api/v1/admin/properties").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":" + clientAId + ",\"name\":\"Keshomes Kilimani\",\"address\":\"Argwings Kodhek\",\"county\":\"Nairobi\",\"segment\":\"RESIDENTIAL\",\"unitCount\":2}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number propAId = JsonPath.read(propResp, "$.id");

        mvc.perform(post("/api/v1/admin/properties/" + propAId + "/units/import").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"csv\":\"unitNumber,floorLabel,unitType,monthlyRent\\nA1,1st,2BR,45000\\nA2,1st,1BR,30000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(2));

        // 4. Landlord A logs in and creates Tenant 1 on unit A1
        String landlordAJwt = "Bearer " + loginAs("alpha@kezara.test", "LandlordPass-123", testIp);
        String unitsResp = mvc.perform(get("/api/v1/landlord/properties/" + propAId + "/units")
                        .header("Authorization", landlordAJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        Number unitA1Id = JsonPath.read(unitsResp, "$[0].id");

        String tenancyResp = mvc.perform(post("/api/v1/landlord/tenants").header("Authorization", landlordAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitId\":" + unitA1Id + ",\"fullName\":\"Tenant One\",\"email\":\"tenant1@kezara.test\",\"phone\":\"0722000111\",\"startDate\":\"2026-12-01\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number tenancyId = JsonPath.read(tenancyResp, "$.id");
        String tenantInvite = JsonPath.read(tenancyResp, "$.inviteToken");

        // 5. Tenant 1 sets password, logs in, views unit, submits repair
        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + tenantInvite + "\",\"newPassword\":\"TenantPass-1234\",\"consent\":true}"))
                .andExpect(status().isOk());

        String tenantJwt = "Bearer " + loginAs("tenant1@kezara.test", "TenantPass-1234", testIp);
        mvc.perform(get("/api/v1/tenant/unit").header("Authorization", tenantJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unitNumber").value("A1"))
                .andExpect(jsonPath("$.propertyName").value("Keshomes Kilimani"));

        mvc.perform(post("/api/v1/tenant/requests").header("Authorization", tenantJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"PLUMBING\",\"urgency\":\"HIGH\",\"description\":\"Shower mixer is leaking badly.\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.propertyName").value("Keshomes Kilimani"))
                .andExpect(jsonPath("$.unitNumber").value("A1"));

        // 6. Role & ownership isolation
        mvc.perform(get("/api/v1/admin/leads").header("Authorization", tenantJwt)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/landlord/properties").header("Authorization", tenantJwt)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/tenant/unit").header("Authorization", landlordAJwt)).andExpect(status().isForbidden());

        String landlordBJwt = "Bearer " + loginAs("beta@kezara.test", "LandlordPass-123", testIp);
        mvc.perform(get("/api/v1/landlord/properties").header("Authorization", landlordBJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/landlord/properties/" + propAId + "/units").header("Authorization", landlordBJwt))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/landlord/tenants/" + tenancyId + "/resend-invite").header("Authorization", landlordBJwt))
                .andExpect(status().isNotFound());

        // 7. Ending tenancy deactivates tenant access
        mvc.perform(post("/api/v1/landlord/tenancies/" + tenancyId + "/end").header("Authorization", landlordAJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENDED"));

        mvc.perform(post("/api/v1/auth/login").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"tenant1@kezara.test\",\"password\":\"TenantPass-1234\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/tenant/unit").header("Authorization", tenantJwt))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void phase2MaintenanceApprovalQuotingSchedulingAndAttachments() throws Exception {
        String testIp = "10.0.0.88";
        String adminAuth = "Bearer " + loginAs("admin@kezara.test", "ChangeMe-12345", testIp);

        // Setup: landlord + property + unit + tenant
        String clientResp = mvc.perform(post("/api/v1/admin/clients").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Phase2 Landlord\",\"email\":\"p2landlord@kezara.test\",\"phone\":\"0712555666\",\"createLogin\":true}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number clientId = JsonPath.read(clientResp, "$.id");
        String landlordToken = JsonPath.read(clientResp, "$.inviteToken");

        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + landlordToken + "\",\"newPassword\":\"LandlordPass-123\",\"consent\":true}"))
                .andExpect(status().isOk());
        String landlordJwt = "Bearer " + loginAs("p2landlord@kezara.test", "LandlordPass-123", testIp);

        String propResp = mvc.perform(post("/api/v1/admin/properties").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":" + clientId + ",\"name\":\"Phase2 Court\",\"address\":\"Westlands\",\"county\":\"Nairobi\",\"segment\":\"RESIDENTIAL\",\"unitCount\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number propId = JsonPath.read(propResp, "$.id");

        String unitResp = mvc.perform(post("/api/v1/admin/properties/" + propId + "/units").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitNumber\":\"B1\",\"unitType\":\"2BR\",\"monthlyRent\":50000}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number unitId = JsonPath.read(unitResp, "$.id");

        String tenancyResp = mvc.perform(post("/api/v1/landlord/tenants").header("Authorization", landlordJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitId\":" + unitId + ",\"fullName\":\"Phase2 Tenant\",\"email\":\"p2tenant@kezara.test\",\"phone\":\"0722777888\",\"startDate\":\"2026-12-01\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String tenantInvite = JsonPath.read(tenancyResp, "$.inviteToken");

        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + tenantInvite + "\",\"newPassword\":\"TenantPass-1234\",\"consent\":true}"))
                .andExpect(status().isOk());
        String tenantJwt = "Bearer " + loginAs("p2tenant@kezara.test", "TenantPass-1234", testIp);

        // Landlord sets auto-approve limit KES 5000 & emergency pre-approved
        mvc.perform(put("/api/v1/landlord/properties/" + propId + "/approval-rules").header("Authorization", landlordJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"autoApproveLimit\":5000,\"emergencyPreapproved\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.autoApproveLimit").value(5000));

        // 1. Routine request starts at PENDING_LANDLORD
        String req1 = mvc.perform(post("/api/v1/tenant/requests").header("Authorization", tenantJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"INSTALLATION\",\"subType\":\"Curtain rod\",\"urgency\":\"ROUTINE\",\"description\":\"Need curtain rods installed in living room.\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_LANDLORD"))
                .andReturn().getResponse().getContentAsString();
        Number req1Id = JsonPath.read(req1, "$.id");

        // 2. Emergency request skips straight to COMPANY_REVIEW
        mvc.perform(post("/api/v1/tenant/requests").header("Authorization", tenantJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"ELECTRICAL\",\"urgency\":\"EMERGENCY\",\"description\":\"Main breaker box is sparking and smoking.\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPANY_REVIEW"));

        // 3. Tenant uploads a photo attachment on req1
        MockMultipartFile photo = new MockMultipartFile("file", "wall.jpg", "image/jpeg", new byte[]{1, 2, 3, 4});
        mvc.perform(multipart("/api/v1/requests/" + req1Id + "/attachments").file(photo)
                        .param("stage", "REPORT")
                        .header("Authorization", tenantJwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("wall.jpg"));

        // 4. Landlord approves req1 -> moves to COMPANY_REVIEW
        mvc.perform(post("/api/v1/landlord/requests/" + req1Id + "/approve").header("Authorization", landlordJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approvalLimit\":5000,\"costBearer\":\"LANDLORD\",\"note\":\"Approved\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPANY_REVIEW"));

        // 5. Admin creates a vendor, quotes under limit (auto-approved -> APPROVED), schedules, completes
        String vendorResp = mvc.perform(post("/api/v1/admin/vendors").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"John Fundi\",\"trade\":\"INSTALLATION\",\"phone\":\"0733111222\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number vendorId = JsonPath.read(vendorResp, "$.id");

        mvc.perform(post("/api/v1/admin/requests/" + req1Id + "/quote").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quotedAmount\":3500,\"costBearer\":\"LANDLORD\",\"note\":\"Standard install\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mvc.perform(post("/api/v1/admin/requests/" + req1Id + "/schedule").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vendorId\":" + vendorId + ",\"scheduledAt\":\"2026-12-02T09:00:00Z\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SCHEDULED"))
                .andExpect(jsonPath("$.vendorName").value("John Fundi"));

        mvc.perform(post("/api/v1/admin/requests/" + req1Id + "/complete").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"finalCost\":3500,\"completionNotes\":\"Installed cleanly\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void phase3CleaningCatalogBookingAndRecurrence() throws Exception {
        String testIp = "10.0.0.77";
        String adminAuth = "Bearer " + loginAs("admin@kezara.test", "ChangeMe-12345", testIp);

        // Setup: landlord + property + 2BR unit + tenant
        String clientResp = mvc.perform(post("/api/v1/admin/clients").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Phase3 Landlord\",\"email\":\"p3landlord@kezara.test\",\"phone\":\"0712888999\",\"createLogin\":true}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number clientId = JsonPath.read(clientResp, "$.id");
        String landlordToken = JsonPath.read(clientResp, "$.inviteToken");

        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + landlordToken + "\",\"newPassword\":\"LandlordPass-123\",\"consent\":true}"))
                .andExpect(status().isOk());
        String landlordJwt = "Bearer " + loginAs("p3landlord@kezara.test", "LandlordPass-123", testIp);

        String propResp = mvc.perform(post("/api/v1/admin/properties").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":" + clientId + ",\"name\":\"Phase3 Suites\",\"address\":\"Kilimani\",\"county\":\"Nairobi\",\"segment\":\"RESIDENTIAL\",\"unitCount\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number propId = JsonPath.read(propResp, "$.id");

        String unitResp = mvc.perform(post("/api/v1/admin/properties/" + propId + "/units").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitNumber\":\"C1\",\"unitType\":\"2BR\",\"monthlyRent\":55000}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number unitId = JsonPath.read(unitResp, "$.id");

        String tenancyResp = mvc.perform(post("/api/v1/landlord/tenants").header("Authorization", landlordJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitId\":" + unitId + ",\"fullName\":\"Phase3 Tenant\",\"email\":\"p3tenant@kezara.test\",\"phone\":\"0722111333\",\"startDate\":\"2026-12-01\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String tenantInvite = JsonPath.read(tenancyResp, "$.inviteToken");

        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + tenantInvite + "\",\"newPassword\":\"TenantPass-1234\",\"consent\":true}"))
                .andExpect(status().isOk());
        String tenantJwt = "Bearer " + loginAs("p3tenant@kezara.test", "TenantPass-1234", testIp);

        // Tenant views seeded catalog with 2BR pricing (Standard: 2000 + 2*500 = 3000)
        String catResp = mvc.perform(get("/api/v1/tenant/cleaning/catalog").header("Authorization", tenantJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].estimatedPrice").value(3000.0))
                .andReturn().getResponse().getContentAsString();
        Number serviceId = JsonPath.read(catResp, "$[0].id");

        // Tenant books a weekly cleaning
        String bookResp = mvc.perform(post("/api/v1/tenant/cleaning/bookings").header("Authorization", tenantJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceId\":" + serviceId + ",\"scheduledDate\":\"2026-12-10\",\"timeSlot\":\"MORNING\",\"recurrence\":\"WEEKLY\",\"paymentRef\":\"MPESA123\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.quotedPrice").value(3000.0))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        Number bookingId = JsonPath.read(bookResp, "$.id");

        // Admin confirms and then completes -> recurring next week booking is auto-created!
        mvc.perform(post("/api/v1/admin/cleaning/bookings/" + bookingId + "/status").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        mvc.perform(post("/api/v1/admin/cleaning/bookings/" + bookingId + "/status").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Tenant now sees 2 bookings (completed + next week's recurring booking)
        mvc.perform(get("/api/v1/tenant/cleaning/bookings").header("Authorization", tenantJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void phase4RentPaybillStatementsCleaningEditAndClientTermination() throws Exception {
        String testIp = "10.0.0.66";
        String adminAuth = "Bearer " + loginAs("admin@kezara.test", "ChangeMe-12345", testIp);

        // Setup: landlord + property + unit (40,000 rent) + tenant
        String clientResp = mvc.perform(post("/api/v1/admin/clients").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Phase4 Landlord\",\"email\":\"p4landlord@kezara.test\",\"phone\":\"0712444555\",\"createLogin\":true}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number clientId = JsonPath.read(clientResp, "$.id");
        String landlordToken = JsonPath.read(clientResp, "$.inviteToken");

        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + landlordToken + "\",\"newPassword\":\"LandlordPass-123\",\"consent\":true}"))
                .andExpect(status().isOk());
        String landlordJwt = "Bearer " + loginAs("p4landlord@kezara.test", "LandlordPass-123", testIp);

        String propResp = mvc.perform(post("/api/v1/admin/properties").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":" + clientId + ",\"name\":\"Phase4 Plaza\",\"address\":\"Kileleshwa\",\"county\":\"Nairobi\",\"segment\":\"RESIDENTIAL\",\"unitCount\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number propId = JsonPath.read(propResp, "$.id");

        String unitResp = mvc.perform(post("/api/v1/admin/properties/" + propId + "/units").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitNumber\":\"D1\",\"unitType\":\"2BR\",\"monthlyRent\":40000}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number unitId = JsonPath.read(unitResp, "$.id");

        String tenancyResp = mvc.perform(post("/api/v1/landlord/tenants").header("Authorization", landlordJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitId\":" + unitId + ",\"fullName\":\"Phase4 Tenant\",\"email\":\"p4tenant@kezara.test\",\"phone\":\"0722444666\",\"startDate\":\"2026-12-01\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String tenantInvite = JsonPath.read(tenancyResp, "$.inviteToken");

        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + tenantInvite + "\",\"newPassword\":\"TenantPass-1234\",\"consent\":true}"))
                .andExpect(status().isOk());
        String tenantJwt = "Bearer " + loginAs("p4tenant@kezara.test", "TenantPass-1234", testIp);

        // 1. Admin configures paybill & 10% management fee, generates 2026-12 charges
        mvc.perform(put("/api/v1/admin/rent/properties/" + propId + "/billing").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paybillOrTill\":\"522522\",\"accountFormat\":\"Unit number (D1)\",\"feeType\":\"PERCENTAGE\",\"feeValue\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paybillOrTill").value("522522"));

        mvc.perform(post("/api/v1/admin/rent/charges/generate").param("billingMonth", "2026-12")
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk());

        // 2. Tenant views paybill & charge, submits M-Pesa payment
        String rentSummary = mvc.perform(get("/api/v1/tenant/rent").header("Authorization", tenantJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paybillOrTill").value("522522"))
                .andReturn().getResponse().getContentAsString();
        Number chargeId = JsonPath.read(rentSummary, "$.charges[0].id");

        String subResp = mvc.perform(post("/api/v1/tenant/rent/payments").header("Authorization", tenantJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rentChargeId\":" + chargeId + ",\"mpesaCode\":\"QWE123456\",\"amount\":40000,\"paidDate\":\"2026-12-03\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andReturn().getResponse().getContentAsString();
        Number subId = JsonPath.read(subResp, "$.id");

        // Duplicate M-Pesa code rejected
        mvc.perform(post("/api/v1/tenant/rent/payments").header("Authorization", tenantJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rentChargeId\":" + chargeId + ",\"mpesaCode\":\"QWE123456\",\"amount\":40000,\"paidDate\":\"2026-12-03\"}"))
                .andExpect(status().isConflict());

        // 3. Landlord confirms payment, admin generates statement (10% of 40,000 = 4,000)
        mvc.perform(post("/api/v1/landlord/payments/" + subId + "/confirm").header("Authorization", landlordJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        mvc.perform(post("/api/v1/admin/rent/statements").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"propertyId\":" + propId + ",\"billingMonth\":\"2026-12\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rentCollected").value(40000.0))
                .andExpect(jsonPath("$.managementFee").value(4000.0))
                .andExpect(jsonPath("$.netToLandlord").value(36000.0));

        // 4. Admin adds a custom cleaning package and edits its price (leaving seeded packages untouched)
        String customPkg = mvc.perform(post("/api/v1/admin/cleaning/catalog").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"TEST_CUSTOM_CLEAN\",\"name\":\"Custom Clean\",\"description\":\"Custom\",\"basePrice\":3000,\"pricePerBedroom\":500,\"durationMinutes\":120}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number customItemId = JsonPath.read(customPkg, "$.id");
        mvc.perform(put("/api/v1/admin/cleaning/catalog/" + customItemId).header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Custom Clean Updated\",\"description\":\"Updated\",\"basePrice\":3500,\"pricePerBedroom\":600,\"durationMinutes\":150}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.basePrice").value(3500.0));

        // 5. Admin terminates client -> landlord & tenant logins deactivated
        mvc.perform(post("/api/v1/admin/clients/" + clientId + "/terminate").header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mvc.perform(get("/api/v1/landlord/properties").header("Authorization", landlordJwt))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/tenant/unit").header("Authorization", tenantJwt))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void phase5ConstructionProjectsFromWonLeadAndClientPortal() throws Exception {
        String testIp = "10.0.0.55";
        String adminAuth = "Bearer " + loginAs("admin@kezara.test", "ChangeMe-12345", testIp);

        // Create a client with portal login
        String clientResp = mvc.perform(post("/api/v1/admin/clients").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Phase5 Owner\",\"email\":\"p5owner@kezara.test\",\"phone\":\"0712666777\",\"createLogin\":true}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number clientId = JsonPath.read(clientResp, "$.id");
        String ownerToken = JsonPath.read(clientResp, "$.inviteToken");

        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + ownerToken + "\",\"newPassword\":\"OwnerPass-1234\",\"consent\":true}"))
                .andExpect(status().isOk());
        String ownerJwt = "Bearer " + loginAs("p5owner@kezara.test", "OwnerPass-1234", testIp);

        // Submit a construction quote lead and move it to WON
        String leadJson = "{\"fullName\":\"Phase5 Owner\",\"phone\":\"0712666777\",\"clientType\":\"LANDLORD\",\"division\":\"CONSTRUCTION\",\"location\":\"Karen, Nairobi\",\"consent\":true}";
        String leadResp = mvc.perform(post("/api/v1/public/leads").header("X-Public-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(leadJson))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String ref = JsonPath.read(leadResp, "$.reference");

        String listResp = mvc.perform(get("/api/v1/admin/leads").param("q", ref).header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Number leadId = JsonPath.read(listResp, "$.items[0].id");

        // Cannot convert before WON
        mvc.perform(post("/api/v1/admin/projects/from-lead/" + leadId).header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":" + clientId + ",\"projectName\":\"Karen Fit-Out\",\"contractValue\":1500000}"))
                .andExpect(status().isConflict());

        // Move NEW -> CONTACTED -> QUOTED -> WON
        for (String st : new String[]{"CONTACTED", "QUOTED", "WON"}) {
            mvc.perform(patch("/api/v1/admin/leads/" + leadId + "/status").header("Authorization", adminAuth)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + st + "\"}"))
                    .andExpect(status().isOk());
        }

        // Convert WON lead to project
        String projResp = mvc.perform(post("/api/v1/admin/projects/from-lead/" + leadId).header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":" + clientId + ",\"projectName\":\"Karen Fit-Out\",\"contractValue\":1500000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Karen Fit-Out"))
                .andReturn().getResponse().getContentAsString();
        Number projId = JsonPath.read(projResp, "$.id");

        // Add budget line, site update, subcontractor, and payment certificate
        mvc.perform(post("/api/v1/admin/projects/" + projId + "/budget").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"Materials\",\"description\":\"Cement & steel\",\"estimatedAmount\":400000,\"actualAmount\":380000}"))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/v1/admin/projects/" + projId + "/updates").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Site mobilisation\",\"notes\":\"Materials delivered on site.\"}"))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/v1/admin/projects/" + projId + "/certificates").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"30% Mobilisation Deposit\",\"amount\":450000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ISSUED"));

        // Client/owner views their project progress & certificates
        mvc.perform(get("/api/v1/landlord/projects/" + projId).header("Authorization", ownerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stages.length()").value(3))
                .andExpect(jsonPath("$.certificates.length()").value(1))
                .andExpect(jsonPath("$.totalEstimated").value(400000.0));
    }

    @Test
    void phase6AdminReportingSummary() throws Exception {
        String testIp = "10.0.0.44";
        String adminAuth = "Bearer " + loginAs("admin@kezara.test", "ChangeMe-12345", testIp);

        mvc.perform(get("/api/v1/admin/reports/summary").header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revenue").exists())
                .andExpect(jsonPath("$.portfolio").exists())
                .andExpect(jsonPath("$.maintenance").exists())
                .andExpect(jsonPath("$.vendorPerformance").isArray());
    }

    @Test
    void section5CrossTenantAndCrossLandlordIsolation() throws Exception {
        String testIp = "10.0.0.33";
        String adminAuth = "Bearer " + loginAs("admin@kezara.test", "ChangeMe-12345", testIp);

        // Landlord A + Property A + Unit A + Tenant A
        String cAResp = mvc.perform(post("/api/v1/admin/clients").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Iso Landlord A\",\"email\":\"isoa@kezara.test\",\"phone\":\"0712000001\",\"createLogin\":true}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number cAId = JsonPath.read(cAResp, "$.id");
        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + JsonPath.read(cAResp, "$.inviteToken") + "\",\"newPassword\":\"LandlordPass-123\",\"consent\":true}"))
                .andExpect(status().isOk());
        String lAJwt = "Bearer " + loginAs("isoa@kezara.test", "LandlordPass-123", testIp);

        String pAResp = mvc.perform(post("/api/v1/admin/properties").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":" + cAId + ",\"name\":\"Iso Prop A\",\"address\":\"Lavington\",\"county\":\"Nairobi\",\"segment\":\"RESIDENTIAL\",\"unitCount\":1}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number pAId = JsonPath.read(pAResp, "$.id");

        String uAResp = mvc.perform(post("/api/v1/admin/properties/" + pAId + "/units").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitNumber\":\"A10\",\"unitType\":\"1BR\",\"monthlyRent\":30000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number uAId = JsonPath.read(uAResp, "$.id");

        String tAResp = mvc.perform(post("/api/v1/landlord/tenants").header("Authorization", lAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitId\":" + uAId + ",\"fullName\":\"Iso Tenant A\",\"email\":\"isotena@kezara.test\",\"phone\":\"0722000001\",\"startDate\":\"2026-12-01\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + JsonPath.read(tAResp, "$.inviteToken") + "\",\"newPassword\":\"TenantPass-1234\",\"consent\":true}"))
                .andExpect(status().isOk());
        String tAJwt = "Bearer " + loginAs("isotena@kezara.test", "TenantPass-1234", testIp);

        // Landlord B + Property B + Unit B + Tenant B
        String cBResp = mvc.perform(post("/api/v1/admin/clients").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Iso Landlord B\",\"email\":\"isob@kezara.test\",\"phone\":\"0712000002\",\"createLogin\":true}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number cBId = JsonPath.read(cBResp, "$.id");
        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + JsonPath.read(cBResp, "$.inviteToken") + "\",\"newPassword\":\"LandlordPass-123\",\"consent\":true}"))
                .andExpect(status().isOk());
        String lBJwt = "Bearer " + loginAs("isob@kezara.test", "LandlordPass-123", testIp);

        String pBResp = mvc.perform(post("/api/v1/admin/properties").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":" + cBId + ",\"name\":\"Iso Prop B\",\"address\":\"South B\",\"county\":\"Nairobi\",\"segment\":\"RESIDENTIAL\",\"unitCount\":1}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number pBId = JsonPath.read(pBResp, "$.id");

        String uBResp = mvc.perform(post("/api/v1/admin/properties/" + pBId + "/units").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitNumber\":\"B10\",\"unitType\":\"1BR\",\"monthlyRent\":25000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number uBId = JsonPath.read(uBResp, "$.id");

        String tBResp = mvc.perform(post("/api/v1/landlord/tenants").header("Authorization", lBJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitId\":" + uBId + ",\"fullName\":\"Iso Tenant B\",\"email\":\"isotenb@kezara.test\",\"phone\":\"0722000002\",\"startDate\":\"2026-12-01\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + JsonPath.read(tBResp, "$.inviteToken") + "\",\"newPassword\":\"TenantPass-1234\",\"consent\":true}"))
                .andExpect(status().isOk());
        String tBJwt = "Bearer " + loginAs("isotenb@kezara.test", "TenantPass-1234", testIp);

        // Tenant A creates a repair, cleaning booking, and rent submission; Admin creates a project for Client A
        String reqAResp = mvc.perform(post("/api/v1/tenant/requests").header("Authorization", tAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"PLUMBING\",\"urgency\":\"ROUTINE\",\"description\":\"Tap dripping in bathroom.\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number reqAId = JsonPath.read(reqAResp, "$.id");

        String catAResp = mvc.perform(get("/api/v1/tenant/cleaning/catalog").header("Authorization", tAJwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Number svcId = JsonPath.read(catAResp, "$[0].id");
        String clnAResp = mvc.perform(post("/api/v1/tenant/cleaning/bookings").header("Authorization", tAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceId\":" + svcId + ",\"scheduledDate\":\"2026-12-15\",\"timeSlot\":\"MORNING\",\"recurrence\":\"ONE_TIME\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number clnAId = JsonPath.read(clnAResp, "$.id");

        String payAResp = mvc.perform(post("/api/v1/tenant/rent/payments").header("Authorization", tAJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mpesaCode\":\"ISO123456\",\"amount\":30000,\"paidDate\":\"2026-12-02\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number payAId = JsonPath.read(payAResp, "$.id");

        String projAResp = mvc.perform(post("/api/v1/admin/projects").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":" + cAId + ",\"name\":\"Iso Project A\",\"location\":\"Lavington\",\"contractValue\":500000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number projAId = JsonPath.read(projAResp, "$.id");

        // Cross-tenant isolation: Tenant B cannot access Tenant A's repair attachments or cancel Tenant A's cleaning
        mvc.perform(get("/api/v1/requests/" + reqAId + "/attachments").header("Authorization", tBJwt))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/tenant/cleaning/bookings/" + clnAId + "/cancel").header("Authorization", tBJwt))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/tenant/requests").header("Authorization", tBJwt))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/tenant/cleaning/bookings").header("Authorization", tBJwt))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));

        // Cross-landlord isolation: Landlord B cannot touch Landlord A's requests, rules, payments, or projects
        mvc.perform(post("/api/v1/landlord/requests/" + reqAId + "/approve").header("Authorization", lBJwt))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/landlord/requests/" + reqAId + "/decline").header("Authorization", lBJwt)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Nope\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/landlord/properties/" + pAId + "/approval-rules").header("Authorization", lBJwt)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"autoApproveLimit\":1000,\"emergencyPreapproved\":true}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/landlord/payments/" + payAId + "/confirm").header("Authorization", lBJwt))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/landlord/projects/" + projAId).header("Authorization", lBJwt))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/landlord/payments").header("Authorization", lBJwt))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void houseHuntingMediaLandlordConfirmAndVacancyRule() throws Exception {
        String testIp = "10.0.0.22";
        String adminAuth = "Bearer " + loginAs("admin@kezara.test", "ChangeMe-12345", testIp);

        String cResp = mvc.perform(post("/api/v1/admin/clients").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"HH Landlord\",\"email\":\"hh@kezara.test\",\"phone\":\"0712000099\",\"createLogin\":true}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number cId = JsonPath.read(cResp, "$.id");
        mvc.perform(post("/api/v1/auth/set-password").header("X-Public-Key", KEY).header("X-Client-IP", testIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + JsonPath.read(cResp, "$.inviteToken") + "\",\"newPassword\":\"LandlordPass-123\",\"consent\":true}"))
                .andExpect(status().isOk());
        String lJwt = "Bearer " + loginAs("hh@kezara.test", "LandlordPass-123", testIp);

        String pResp = mvc.perform(post("/api/v1/admin/properties").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":" + cId + ",\"name\":\"HH Residency\",\"address\":\"Ruaka\",\"county\":\"Kiambu\",\"segment\":\"RESIDENTIAL\",\"unitCount\":2}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number pId = JsonPath.read(pResp, "$.id");

        String u1Resp = mvc.perform(post("/api/v1/admin/properties/" + pId + "/units").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitNumber\":\"H1\",\"unitType\":\"2BR\",\"monthlyRent\":38000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number u1Id = JsonPath.read(u1Resp, "$.id");

        String u2Resp = mvc.perform(post("/api/v1/admin/properties/" + pId + "/units").header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitNumber\":\"H2\",\"unitType\":\"1BR\",\"monthlyRent\":28000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number u2Id = JsonPath.read(u2Resp, "$.id");

        // Occupy H2 with a tenant
        mvc.perform(post("/api/v1/landlord/tenants").header("Authorization", lJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitId\":" + u2Id + ",\"fullName\":\"HH Tenant\",\"email\":\"hhten@kezara.test\",\"phone\":\"0722000099\",\"startDate\":\"2026-12-01\"}"))
                .andExpect(status().isCreated());

        // Admin uploads a property photo
        MockMultipartFile pic = new MockMultipartFile("file", "front.jpg", "image/jpeg", new byte[]{1, 2, 3, 4});
        String mResp = mvc.perform(multipart("/api/v1/admin/properties/" + pId + "/media").file(pic)
                        .param("caption", "Front view").header("Authorization", adminAuth))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number mId = JsonPath.read(mResp, "$.id");

        // Before landlord confirms, unit H1 is NOT public and media is NOT public
        mvc.perform(get("/api/v1/public/listings").param("q", "HH Residency").header("X-Public-Key", KEY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/public/listings/media/" + mId).header("X-Public-Key", KEY))
                .andExpect(status().isNotFound());

        // Landlord confirms property -> vacant H1 appears with media; occupied H2 does NOT
        mvc.perform(post("/api/v1/landlord/properties/" + pId + "/confirm-listing?confirmed=true").header("Authorization", lJwt))
                .andExpect(status().isOk()).andExpect(jsonPath("$.listingConfirmed").value(true));

        mvc.perform(get("/api/v1/public/listings").param("q", "HH Residency").header("X-Public-Key", KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].unitNumber").value("H1"))
                .andExpect(jsonPath("$[0].media.length()").value(1));

        mvc.perform(get("/api/v1/public/listings/media/" + mId).header("X-Public-Key", KEY))
                .andExpect(status().isOk());

        // Admin disables H1 from house hunting -> hidden
        mvc.perform(post("/api/v1/admin/properties/" + pId + "/units/" + u1Id + "/toggle-listing").header("Authorization", adminAuth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.listedForRent").value(false));
        mvc.perform(get("/api/v1/public/listings").param("q", "HH Residency").header("X-Public-Key", KEY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    private String login() throws Exception {
        return loginAs("admin@kezara.test", "ChangeMe-12345", "127.0.0.1");
    }

    private String loginAs(String email, String password, String clientIp) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .header("X-Public-Key", KEY)
                        .header("X-Client-IP", clientIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }
}
