package com.kezara.platform.service;

import com.kezara.platform.domain.Enums.AttachmentStage;
import com.kezara.platform.domain.Enums.Role;
import com.kezara.platform.domain.RequestAttachment;
import com.kezara.platform.domain.ServiceRequest;
import com.kezara.platform.domain.User;
import com.kezara.platform.dto.Dtos.AttachmentView;
import com.kezara.platform.repo.RequestAttachmentRepository;
import com.kezara.platform.repo.ServiceRequestRepository;
import com.kezara.platform.repo.UserRepository;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Stores photo/video attachments on disk (or object storage in prod), never inside SQL Server.
 */
@Service
public class AttachmentService {

    private static final long MAX_BYTES = 10L * 1024 * 1024; // 10 MB
    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp", "video/mp4", "application/pdf"
    );

    private final RequestAttachmentRepository attachments;
    private final ServiceRequestRepository requests;
    private final UserRepository users;
    private final Path uploadRoot;

    public AttachmentService(RequestAttachmentRepository attachments, ServiceRequestRepository requests,
                             UserRepository users,
                             @Value("${kezara.storage.upload-dir:./uploads}") String uploadDir) {
        this.attachments = attachments;
        this.requests = requests;
        this.users = users;
        this.uploadRoot = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    @Transactional(readOnly = true)
    public List<AttachmentView> list(Long requestId, AuthUser actor) {
        ServiceRequest r = requireAccess(requestId, actor);
        return attachments.findByRequestIdOrderByCreatedAtAsc(r.getId()).stream()
                .map(AttachmentView::from)
                .toList();
    }

    @Transactional
    public AttachmentView upload(Long requestId, AttachmentStage stage, MultipartFile file, AuthUser actor) {
        ServiceRequest r = requireAccess(requestId, actor);
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a file to upload");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "File exceeds 10 MB limit");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_TYPES.contains(contentType.toLowerCase())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Allowed file types: JPEG, PNG, WebP, MP4, PDF");
        }

        String originalName = file.getOriginalFilename() == null ? "attachment" : Path.of(file.getOriginalFilename()).getFileName().toString();
        if (originalName.length() > 180) {
            originalName = originalName.substring(0, 180);
        }
        String storageKey = r.getReference() + "/" + UUID.randomUUID() + "-" + originalName.replaceAll("[^A-Za-z0-9._-]", "_");
        Path target = uploadRoot.resolve(storageKey).normalize();
        if (!target.startsWith(uploadRoot)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid file path");
        }
        try {
            Files.createDirectories(target.getParent());
            file.transferTo(target);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save file");
        }

        User uploader = users.findById(actor.id()).orElse(null);
        RequestAttachment a = new RequestAttachment();
        a.setRequest(r);
        a.setUploadedBy(uploader);
        a.setStage(stage != null ? stage : AttachmentStage.REPORT);
        a.setFileName(originalName);
        a.setContentType(contentType.toLowerCase());
        a.setFileSize(file.getSize());
        a.setStorageKey(storageKey);
        return AttachmentView.from(attachments.save(a));
    }

    @Transactional(readOnly = true)
    public LoadedAttachment load(Long requestId, Long attachmentId, AuthUser actor) {
        ServiceRequest r = requireAccess(requestId, actor);
        RequestAttachment a = attachments.findById(attachmentId)
                .filter(att -> att.getRequest().getId().equals(r.getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Attachment not found"));
        try {
            Path path = uploadRoot.resolve(a.getStorageKey()).normalize();
            Resource resource = new UrlResource(path.toUri());
            if (!resource.exists()) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Attachment file not found");
            }
            return new LoadedAttachment(a, resource);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Attachment file not found");
        }
    }

    private ServiceRequest requireAccess(Long requestId, AuthUser actor) {
        ServiceRequest r = requests.findById(requestId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Service request not found"));
        if (actor.role() == Role.ADMIN || actor.role() == Role.STAFF) {
            return r;
        }
        if (actor.role() == Role.TENANT && r.getSubmittedBy() != null && r.getSubmittedBy().getId().equals(actor.id())) {
            return r;
        }
        if (actor.role() == Role.LANDLORD && r.getUnit() != null
                && r.getUnit().getProperty().getClient().getUser() != null
                && r.getUnit().getProperty().getClient().getUser().getId().equals(actor.id())) {
            return r;
        }
        throw new ApiException(HttpStatus.NOT_FOUND, "Service request not found");
    }

    public record LoadedAttachment(RequestAttachment meta, Resource resource) {}
}
