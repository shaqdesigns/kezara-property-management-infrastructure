package com.kezara.platform.web;

import com.kezara.platform.domain.Enums.AttachmentStage;
import com.kezara.platform.dto.Dtos.AttachmentView;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.service.AttachmentService;
import com.kezara.platform.service.AttachmentService.LoadedAttachment;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@RequestMapping("/api/v1/requests/{requestId}/attachments")
@Tag(name = "Service request attachments")
@SecurityRequirement(name = "bearerAuth")
public class RequestAttachmentController {

    /**
     * Upload multiple photo/video attachments for a service request. Minimum 5 files are required.
     */
    @PostMapping(value = "/batch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload multiple photos or videos (minimum 5) for a service request")
    public List<AttachmentView> uploadMultiple(
            @PathVariable Long requestId,
            @RequestParam(defaultValue = "REPORT") AttachmentStage stage,
            @RequestParam("files") MultipartFile[] files,
            @AuthenticationPrincipal AuthUser actor) {
        if (files == null || files.length < 5) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "At least 5 image/video files must be uploaded");
        }
        // Upload each file using the existing service method and collect results
        return java.util.Arrays.stream(files)
                .map(file -> attachments.upload(requestId, stage, file, actor))
                .toList();
    }

    private final AttachmentService attachments;

    public RequestAttachmentController(AttachmentService attachments) {
        this.attachments = attachments;
    }

    @GetMapping
    @Operation(summary = "List photo/video attachments on a service request")
    public List<AttachmentView> list(@PathVariable Long requestId, @AuthenticationPrincipal AuthUser actor) {
        return attachments.list(requestId, actor);
    }

    @PostMapping(value = {"", "/single"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload a photo or video attachment")
    public AttachmentView upload(@PathVariable Long requestId,
                                 @RequestParam(defaultValue = "REPORT") AttachmentStage stage,
                                 @RequestParam("file") MultipartFile file,
                                 @AuthenticationPrincipal AuthUser actor) {
        return attachments.upload(requestId, stage, file, actor);
    }

    @GetMapping("/{attachmentId}")
    @Operation(summary = "Download an attachment")
    public ResponseEntity<Resource> download(@PathVariable Long requestId,
                                             @PathVariable Long attachmentId,
                                             @AuthenticationPrincipal AuthUser actor) {
        LoadedAttachment loaded = attachments.load(requestId, attachmentId, actor);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(loaded.meta().getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + loaded.meta().getFileName() + "\"")
                .body(loaded.resource());
    }
}
