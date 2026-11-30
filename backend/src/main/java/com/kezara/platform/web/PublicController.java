package com.kezara.platform.web;

import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.service.HouseHuntingService;
import com.kezara.platform.service.LeadService;
import com.kezara.platform.service.PropertyMediaService;
import com.kezara.platform.service.ServiceRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

/** Called only by the Node.js frontend server, always with the X-Public-Key header. */
@RestController
@RequestMapping("/api/v1/public")
@Tag(name = "Public intake")
@SecurityRequirement(name = "publicKey")
public class PublicController {

    private final LeadService leads;
    private final ServiceRequestService requests;
    private final HouseHuntingService houseHunting;
    private final PropertyMediaService media;

    public PublicController(LeadService leads, ServiceRequestService requests,
                            HouseHuntingService houseHunting, PropertyMediaService media) {
        this.leads = leads;
        this.requests = requests;
        this.houseHunting = houseHunting;
        this.media = media;
    }

    @PostMapping("/leads")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Submit a quote request")
    public Receipt createLead(@Valid @RequestBody LeadCreate body) {
        return leads.create(body);
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Submit a repair / maintenance request")
    public Receipt createRequest(@Valid @RequestBody RequestCreate body) {
        return requests.create(body);
    }

    @GetMapping("/requests/{reference}")
    @Operation(summary = "Track a request by reference and the phone number used to submit it")
    public TrackResult track(@PathVariable String reference, @RequestParam String phone) {
        return requests.track(reference, phone);
    }

    @GetMapping("/listings")
    @Operation(summary = "Browse vacant, landlord-confirmed units available for house hunting")
    public List<HouseHuntingListing> listings(@RequestParam(required = false) String county,
                                              @RequestParam(required = false) BigDecimal maxRent,
                                              @RequestParam(required = false) String q) {
        return houseHunting.search(county, maxRent, q);
    }

    @GetMapping("/listings/media/{mediaId}")
    @Operation(summary = "Stream a photo or video for a landlord-confirmed property")
    public ResponseEntity<Resource> listingMedia(@PathVariable Long mediaId) {
        PropertyMediaService.LoadedMedia loaded = media.loadPublic(mediaId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(loaded.meta().getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + loaded.meta().getFileName() + "\"")
                .body(loaded.resource());
    }
}
