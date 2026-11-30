package com.kezara.platform.web;

import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.service.PortalService;
import com.kezara.platform.service.PropertyAdminService;
import com.kezara.platform.service.PropertyMediaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin: clients, properties, units, tenancies")
@SecurityRequirement(name = "bearerAuth")
public class AdminPropertyController {

    private final PropertyAdminService adminProps;
    private final PortalService portal;
    private final PropertyMediaService media;

    public AdminPropertyController(PropertyAdminService adminProps, PortalService portal, PropertyMediaService media) {
        this.adminProps = adminProps;
        this.portal = portal;
        this.media = media;
    }

    @GetMapping("/clients")
    @Operation(summary = "List property owner clients")
    public List<ClientView> listClients() {
        return adminProps.listClients();
    }

    @PostMapping("/clients")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a property owner client (optionally with a LANDLORD login)")
    public ClientView createClient(@Valid @RequestBody ClientCreate body, @AuthenticationPrincipal AuthUser actor) {
        return adminProps.createClient(body, actor);
    }

    @PostMapping("/clients/{clientId}/resend-invite")
    @Operation(summary = "Invalidate old invite and issue a fresh 72-hour set-password link for a landlord")
    public ClientView resendClientInvite(@PathVariable Long clientId, @AuthenticationPrincipal AuthUser actor) {
        return adminProps.resendClientInvite(clientId, actor);
    }

    @PostMapping("/clients/{clientId}/terminate")
    @Operation(summary = "Terminate a client, deactivate their landlord login and end active tenancies")
    public ClientView terminateClient(@PathVariable Long clientId) {
        return adminProps.terminateClient(clientId);
    }

    @GetMapping("/properties")
    @Operation(summary = "List managed properties")
    public List<PropertyView> listProperties() {
        return adminProps.listProperties();
    }

    @PostMapping("/properties")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a managed property")
    public PropertyView createProperty(@Valid @RequestBody PropertyCreate body) {
        return adminProps.createProperty(body);
    }

    @PutMapping("/properties/{propertyId}/location")
    @Operation(summary = "Set exact GPS map pin (latitude & longitude) for a property")
    public PropertyView updateLocation(@PathVariable Long propertyId, @Valid @RequestBody PropertyLocationUpdate body) {
        return adminProps.updateLocation(propertyId, body);
    }

    @GetMapping("/properties/{propertyId}/units")
    @Operation(summary = "List units in a property")
    public List<UnitView> listUnits(@PathVariable Long propertyId) {
        return adminProps.listUnits(propertyId);
    }

    @PostMapping("/properties/{propertyId}/units")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a unit to a property")
    public UnitView createUnit(@PathVariable Long propertyId, @Valid @RequestBody UnitCreate body) {
        return adminProps.createUnit(propertyId, body);
    }

    @PostMapping("/properties/{propertyId}/units/import")
    @Operation(summary = "Bulk import units from CSV")
    public UnitImportResult importUnits(@PathVariable Long propertyId, @Valid @RequestBody UnitImportRequest body) {
        return adminProps.importUnitsCsv(propertyId, body.csv());
    }

    @GetMapping("/properties/{propertyId}/tenancies")
    @Operation(summary = "List tenancies for a property")
    public List<TenancyView> listTenancies(@PathVariable Long propertyId) {
        return adminProps.listTenanciesByProperty(propertyId);
    }

    @PostMapping("/tenancies")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Onboard a tenant into a unit and issue a one-time set-password link")
    public TenancyView createTenancy(@Valid @RequestBody TenancyCreate body, @AuthenticationPrincipal AuthUser actor) {
        return portal.createTenancyAsAdmin(body, actor);
    }

    @PostMapping("/tenancies/{tenancyId}/end")
    @Operation(summary = "End a tenancy and deactivate the tenant if no active tenancy remains")
    public TenancyView endTenancy(@PathVariable Long tenancyId) {
        return portal.endTenancyAsAdmin(tenancyId);
    }

    @PostMapping("/tenancies/{tenancyId}/resend-invite")
    @Operation(summary = "Invalidate old invite and issue a fresh 72-hour set-password link for a tenant")
    public TenancyView resendTenancyInvite(@PathVariable Long tenancyId, @AuthenticationPrincipal AuthUser actor) {
        return portal.resendTenancyInviteAsAdmin(tenancyId, actor);
    }

    @PostMapping("/properties/{propertyId}/units/{unitId}/toggle-listing")
    @Operation(summary = "Enable or disable a vacant unit on the public house hunting page")
    public UnitView toggleUnitListing(@PathVariable Long propertyId, @PathVariable Long unitId) {
        return adminProps.toggleUnitListing(propertyId, unitId);
    }

    @GetMapping("/properties/{propertyId}/media")
    @Operation(summary = "List uploaded photos/videos for a property")
    public List<PropertyMediaView> listMedia(@PathVariable Long propertyId) {
        return media.listForProperty(propertyId);
    }

    @PostMapping(value = "/properties/{propertyId}/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload a property or unit photo/video")
    public PropertyMediaView uploadMedia(@PathVariable Long propertyId,
                                         @RequestParam(required = false) Long unitId,
                                         @RequestParam("file") MultipartFile file,
                                         @RequestParam(required = false) String caption,
                                         @AuthenticationPrincipal AuthUser actor) {
        return media.upload(propertyId, unitId, file, caption, actor);
    }

    @PostMapping(value = "/properties/{propertyId}/media/batch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload multiple photos/videos at once for a property or unit")
    public List<PropertyMediaView> uploadMediaBatch(@PathVariable Long propertyId,
                                                    @RequestParam(required = false) Long unitId,
                                                    @RequestParam("files") MultipartFile[] files,
                                                    @RequestParam(required = false) String caption,
                                                    @AuthenticationPrincipal AuthUser actor) {
        return media.uploadMany(propertyId, unitId, files, caption, actor);
    }

    @GetMapping("/properties/{propertyId}/media/{mediaId}")
    @Operation(summary = "Download/stream a property photo or video")
    public ResponseEntity<Resource> getMedia(@PathVariable Long propertyId,
                                           @PathVariable Long mediaId,
                                           @AuthenticationPrincipal AuthUser actor) {
        PropertyMediaService.LoadedMedia loaded = media.loadAuthorized(propertyId, mediaId, actor);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(loaded.meta().getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + loaded.meta().getFileName() + "\"")
                .body(loaded.resource());
    }

    @DeleteMapping("/properties/{propertyId}/media/{mediaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a property photo or video")
    public void deleteMedia(@PathVariable Long propertyId, @PathVariable Long mediaId) {
        media.delete(propertyId, mediaId);
    }
}
