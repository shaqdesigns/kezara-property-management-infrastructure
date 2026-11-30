package com.kezara.platform.service;

import com.kezara.platform.domain.Enums.Role;
import com.kezara.platform.domain.Property;
import com.kezara.platform.domain.PropertyMedia;
import com.kezara.platform.domain.PropertyUnit;
import com.kezara.platform.domain.User;
import com.kezara.platform.dto.Dtos.PropertyMediaView;
import com.kezara.platform.repo.PropertyMediaRepository;
import com.kezara.platform.repo.PropertyRepository;
import com.kezara.platform.repo.PropertyUnitRepository;
import com.kezara.platform.repo.UserRepository;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.util.Text;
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

@Service
public class PropertyMediaService {

    private static final long MAX_BYTES = 25L * 1024 * 1024; // 25 MB per file
    private static final int MAX_IMAGES_PER_UNIT = 10;
    private static final int MAX_VIDEOS_PER_UNIT = 2;
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final Set<String> VIDEO_TYPES = Set.of("video/mp4", "video/webm");

    private final PropertyMediaRepository mediaRepo;
    private final PropertyRepository properties;
    private final PropertyUnitRepository units;
    private final UserRepository users;
    private final Path uploadRoot;

    public PropertyMediaService(PropertyMediaRepository mediaRepo, PropertyRepository properties,
                                PropertyUnitRepository units, UserRepository users,
                                @Value("${kezara.storage.upload-dir:./uploads}") String uploadDir) {
        this.mediaRepo = mediaRepo;
        this.properties = properties;
        this.units = units;
        this.users = users;
        this.uploadRoot = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    @Transactional(readOnly = true)
    public List<PropertyMediaView> listForProperty(Long propertyId) {
        if (!properties.existsById(propertyId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Property not found");
        }
        return mediaRepo.findByPropertyIdOrderByCreatedAtAsc(propertyId).stream()
                .map(PropertyMediaView::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PropertyMediaView> listForLandlord(Long propertyId, AuthUser landlord) {
        Property p = properties.findByIdAndClientUserId(propertyId, landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Property not found"));
        return mediaRepo.findByPropertyIdOrderByCreatedAtAsc(p.getId()).stream()
                .map(PropertyMediaView::from)
                .toList();
    }

    @Transactional
    public PropertyMediaView upload(Long propertyId, Long unitId, MultipartFile file, String caption, AuthUser actor) {
        Property p = properties.findById(propertyId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Property not found"));
        PropertyUnit unit = null;
        if (unitId != null) {
            unit = units.findById(unitId)
                    .filter(u -> u.getProperty().getId().equals(propertyId))
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Unit not found"));
        }
        return saveOne(p, unit, file, caption, actor);
    }

    @Transactional
    public List<PropertyMediaView> uploadMany(Long propertyId, Long unitId, MultipartFile[] files,
                                              String caption, AuthUser actor) {
        if (files == null || files.length == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose at least one photo or video to upload");
        }
        Property p = properties.findById(propertyId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Property not found"));
        PropertyUnit unit = null;
        if (unitId != null) {
            unit = units.findById(unitId)
                    .filter(u -> u.getProperty().getId().equals(propertyId))
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Unit not found"));
        }
        List<PropertyMediaView> saved = new java.util.ArrayList<>();
        for (MultipartFile f : files) {
            if (f != null && !f.isEmpty()) {
                saved.add(saveOne(p, unit, f, caption, actor));
            }
        }
        if (saved.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose at least one photo or video to upload");
        }
        return saved;
    }

    private PropertyMediaView saveOne(Property p, PropertyUnit unit, MultipartFile file, String caption, AuthUser actor) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a photo or video to upload");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "File exceeds 25 MB limit");
        }
        String ct = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        String mediaType;
        if (IMAGE_TYPES.contains(ct)) {
            mediaType = "IMAGE";
        } else if (VIDEO_TYPES.contains(ct)) {
            mediaType = "VIDEO";
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Allowed media types: JPEG, PNG, WebP, MP4, WebM");
        }

        if (unit != null) {
            long existing = mediaRepo.countByUnitIdAndMediaType(unit.getId(), mediaType);
            int limit = "IMAGE".equals(mediaType) ? MAX_IMAGES_PER_UNIT : MAX_VIDEOS_PER_UNIT;
            if (existing >= limit) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Unit " + unit.getUnitNumber() + " already has " + limit + " " + mediaType.toLowerCase() + "s");
            }
        }

        String originalName = file.getOriginalFilename() == null ? "media" : Path.of(file.getOriginalFilename()).getFileName().toString();
        if (originalName.length() > 180) {
            originalName = originalName.substring(0, 180);
        }
        String storageKey = "properties/" + p.getId() + "/" + UUID.randomUUID() + "-" + originalName.replaceAll("[^A-Za-z0-9._-]", "_");
        Path target = uploadRoot.resolve(storageKey).normalize();
        if (!target.startsWith(uploadRoot)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid file path");
        }
        try {
            Files.createDirectories(target.getParent());
            file.transferTo(target);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save media file");
        }

        User uploader = users.findById(actor.id()).orElse(null);
        PropertyMedia m = new PropertyMedia();
        m.setProperty(p);
        m.setUnit(unit);
        m.setUploadedBy(uploader);
        m.setMediaType(mediaType);
        m.setFileName(originalName);
        m.setContentType(ct);
        m.setFileSize(file.getSize());
        m.setStorageKey(storageKey);
        m.setCaption(Text.clean(caption));
        return PropertyMediaView.from(mediaRepo.save(m));
    }

    @Transactional
    public void delete(Long propertyId, Long mediaId) {
        PropertyMedia m = mediaRepo.findById(mediaId)
                .filter(pm -> pm.getProperty().getId().equals(propertyId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Media not found"));
        try {
            Files.deleteIfExists(uploadRoot.resolve(m.getStorageKey()).normalize());
        } catch (IOException ignored) {
        }
        mediaRepo.delete(m);
    }

    @Transactional(readOnly = true)
    public LoadedMedia loadPublic(Long mediaId) {
        PropertyMedia m = mediaRepo.findById(mediaId)
                .filter(pm -> pm.getProperty().isListingConfirmed() && pm.getProperty().getClient().isActive())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Media not found"));
        return toLoaded(m);
    }

    @Transactional(readOnly = true)
    public LoadedMedia loadAuthorized(Long propertyId, Long mediaId, AuthUser actor) {
        PropertyMedia m = mediaRepo.findById(mediaId)
                .filter(pm -> pm.getProperty().getId().equals(propertyId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Media not found"));
        if (actor.role() == Role.ADMIN || actor.role() == Role.STAFF) {
            return toLoaded(m);
        }
        if (actor.role() == Role.LANDLORD
                && m.getProperty().getClient().getUser() != null
                && m.getProperty().getClient().getUser().getId().equals(actor.id())) {
            return toLoaded(m);
        }
        throw new ApiException(HttpStatus.NOT_FOUND, "Media not found");
    }

    private LoadedMedia toLoaded(PropertyMedia m) {
        try {
            Path path = uploadRoot.resolve(m.getStorageKey()).normalize();
            Resource resource = new UrlResource(path.toUri());
            if (!resource.exists()) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Media file not found");
            }
            return new LoadedMedia(m, resource);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Media file not found");
        }
    }

    public record LoadedMedia(PropertyMedia meta, Resource resource) {}
}
