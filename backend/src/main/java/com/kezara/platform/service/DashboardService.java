package com.kezara.platform.service;

import com.kezara.platform.domain.Enums.LeadStatus;
import com.kezara.platform.domain.Enums.RequestStatus;
import com.kezara.platform.domain.Enums.Urgency;
import com.kezara.platform.dto.Dtos.Summary;
import com.kezara.platform.repo.LeadRepository;
import com.kezara.platform.repo.ServiceRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DashboardService {

    private static final List<RequestStatus> OPEN = Arrays.stream(RequestStatus.values())
            .filter(StatusFlow::isOpen).toList();

    private final LeadRepository leads;
    private final ServiceRequestRepository requests;

    public DashboardService(LeadRepository leads, ServiceRequestRepository requests) {
        this.leads = leads;
        this.requests = requests;
    }

    @Transactional(readOnly = true)
    public Summary summary() {
        Map<String, Long> leadsByStatus = new LinkedHashMap<>();
        for (LeadStatus s : LeadStatus.values()) {
            leadsByStatus.put(s.name(), leads.countByStatus(s));
        }
        Map<String, Long> requestsByStatus = new LinkedHashMap<>();
        for (RequestStatus s : RequestStatus.values()) {
            requestsByStatus.put(s.name(), requests.countByStatus(s));
        }
        long openRequests = OPEN.stream().mapToLong(s -> requestsByStatus.get(s.name())).sum();
        return new Summary(
                leadsByStatus.get(LeadStatus.NEW.name()),
                leads.countByCreatedAtAfter(Instant.now().minus(Duration.ofDays(7))),
                openRequests,
                requests.countByUrgencyAndStatusIn(Urgency.EMERGENCY, OPEN),
                leadsByStatus,
                requestsByStatus);
    }
}
