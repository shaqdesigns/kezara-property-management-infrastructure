package com.kezara.platform.service;

import com.kezara.platform.domain.Enums.EntityType;
import com.kezara.platform.domain.StatusHistory;
import com.kezara.platform.domain.User;
import com.kezara.platform.dto.Dtos.HistoryEntry;
import com.kezara.platform.repo.StatusHistoryRepository;
import com.kezara.platform.repo.UserRepository;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Writes and reads the append-only audit trail. Call inside the caller's transaction. */
@Component
public class HistoryService {

    private final StatusHistoryRepository repo;
    private final UserRepository users;

    public HistoryService(StatusHistoryRepository repo, UserRepository users) {
        this.repo = repo;
        this.users = users;
    }

    public void record(EntityType type, Long entityId, String from, String to, Long changedBy, String note) {
        StatusHistory h = new StatusHistory();
        h.setEntityType(type);
        h.setEntityId(entityId);
        h.setFromStatus(from);
        h.setToStatus(to);
        h.setChangedBy(changedBy);
        h.setNote(note);
        repo.save(h);
    }

    public List<HistoryEntry> list(EntityType type, Long entityId) {
        List<StatusHistory> rows = repo.findByEntityTypeAndEntityIdOrderByChangedAtAscIdAsc(type, entityId);
        Set<Long> userIds = rows.stream().map(StatusHistory::getChangedBy)
                .filter(id -> id != null).collect(Collectors.toSet());
        Map<Long, String> names = new HashMap<>();
        for (User u : users.findAllById(userIds)) {
            names.put(u.getId(), u.getFullName());
        }
        return rows.stream()
                .map(h -> new HistoryEntry(h.getFromStatus(), h.getToStatus(),
                        h.getChangedBy() == null ? "System / website" : names.getOrDefault(h.getChangedBy(), "Unknown"),
                        h.getNote(), h.getChangedAt()))
                .toList();
    }
}
