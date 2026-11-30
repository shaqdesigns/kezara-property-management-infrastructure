package com.kezara.platform.service;

import com.kezara.platform.domain.Enums.Division;
import com.kezara.platform.domain.Enums.EntityType;
import com.kezara.platform.domain.Enums.LeadStatus;
import com.kezara.platform.domain.Lead;
import com.kezara.platform.domain.User;
import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.repo.LeadRepository;
import com.kezara.platform.repo.UserRepository;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.util.PhoneNormalizer;
import com.kezara.platform.util.Text;
import com.kezara.platform.web.ApiException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class LeadService {

    private static final String THANKS = "Thank you. Our team will contact you on the number you gave.";

    private final LeadRepository leads;
    private final UserRepository users;
    private final HistoryService history;
    private final ReferenceGenerator references;
    private final NotificationService notifier;

    public LeadService(LeadRepository leads, UserRepository users, HistoryService history,
                       ReferenceGenerator references, NotificationService notifier) {
        this.leads = leads;
        this.users = users;
        this.history = history;
        this.references = references;
        this.notifier = notifier;
    }

    // ------------------------------------------------------------------ public

    @Transactional
    public Receipt create(LeadCreate in) {
        // Honeypot: a real visitor never fills the hidden "website" field. Pretend success, store nothing.
        if (Text.clean(in.website()) != null) {
            return new Receipt("QT-RECEIVED", THANKS);
        }
        String phone = PhoneNormalizer.normalize(in.phone());
        if (phone == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a valid Kenyan phone number");
        }

        Lead l = new Lead();
        l.setReference(references.next("QT", leads::existsByReference));
        l.setFullName(in.fullName().trim());
        String email = Text.clean(in.email());
        l.setEmail(email == null ? null : email.toLowerCase());
        l.setPhone(phone);
        l.setClientType(in.clientType());
        l.setDivision(in.division());
        l.setServiceType(Text.clean(in.serviceType()));
        l.setPropertyType(in.propertyType());
        l.setLocation(in.location().trim());
        l.setBudgetRange(in.budgetRange());
        l.setMessage(Text.clean(in.message()));
        l.setConsentGiven(true);
        l.setConsentAt(Instant.now());
        leads.save(l);

        history.record(EntityType.LEAD, l.getId(), null, LeadStatus.NEW.name(), null, "Submitted via website");
        notifier.leadReceived(l);
        return new Receipt(l.getReference(), THANKS);
    }

    // ------------------------------------------------------------------ admin

    @Transactional(readOnly = true)
    public PageOf<LeadView> search(LeadStatus status, Division division, String q, int page, int size) {
        Specification<Lead> spec = (root, query, cb) -> cb.conjunction();
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (division != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("division"), division));
        }
        String text = Text.clean(q);
        if (text != null) {
            String like = "%" + Text.escapeLike(text.toLowerCase()) + "%";
            String phone = Text.phoneFragment(text);
            spec = spec.and((root, query, cb) -> {
                var byName = cb.like(cb.lower(root.get("fullName")), like, '\\');
                var byRef = cb.like(cb.lower(root.get("reference")), like, '\\');
                if (phone == null) {
                    return cb.or(byName, byRef);
                }
                var byPhone = cb.like(root.get("phone"), "%" + Text.escapeLike(phone) + "%", '\\');
                return cb.or(byName, byRef, byPhone);
            });
        }
        var result = leads.findAll(spec, PageRequest.of(Math.max(page, 0), clampSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageOf.of(result, LeadView::from);
    }

    @Transactional(readOnly = true)
    public LeadDetail detail(Long id) {
        Lead l = find(id);
        return new LeadDetail(LeadView.from(l), history.list(EntityType.LEAD, id),
                List.copyOf(StatusFlow.leadNext(l.getStatus())));
    }

    @Transactional
    public LeadView updateStatus(Long id, LeadStatusUpdate in, AuthUser actor) {
        Lead l = find(id);
        if (!StatusFlow.leadNext(l.getStatus()).contains(in.status())) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "A lead cannot move from " + l.getStatus() + " to " + in.status());
        }
        LeadStatus from = l.getStatus();
        l.setStatus(in.status());
        history.record(EntityType.LEAD, l.getId(), from.name(), in.status().name(), actor.id(), Text.clean(in.note()));
        return LeadView.from(l);
    }

    @Transactional
    public LeadView assign(Long id, AssignRequest in, AuthUser actor) {
        Lead l = find(id);
        User target = null;
        if (in.userId() != null) {
            target = users.findById(in.userId()).filter(User::isActive)
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Choose an active staff member"));
        }
        l.setAssignedTo(target);
        String status = l.getStatus().name();
        history.record(EntityType.LEAD, l.getId(), status, status, actor.id(),
                target == null ? "Unassigned" : "Assigned to " + target.getFullName());
        return LeadView.from(l);
    }

    private Lead find(Long id) {
        return leads.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Lead not found"));
    }

    static int clampSize(int size) {
        return Math.min(Math.max(size, 1), 100);
    }
}
