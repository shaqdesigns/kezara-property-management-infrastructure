package com.kezara.platform.service;

import com.kezara.platform.domain.*;
import com.kezara.platform.domain.Enums.*;
import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.repo.*;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.util.Text;
import com.kezara.platform.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Service
public class ProjectService {

    private final ProjectRepository projects;
    private final ProjectStageRepository stages;
    private final BudgetLineRepository budgetLines;
    private final SiteUpdateRepository updates;
    private final ProjectSubcontractorRepository subcontractors;
    private final PaymentCertificateRepository certificates;
    private final ClientRepository clients;
    private final LeadRepository leads;
    private final VendorRepository vendors;
    private final UserRepository users;
    private final ReferenceGenerator references;

    public ProjectService(ProjectRepository projects, ProjectStageRepository stages,
                          BudgetLineRepository budgetLines, SiteUpdateRepository updates,
                          ProjectSubcontractorRepository subcontractors,
                          PaymentCertificateRepository certificates, ClientRepository clients,
                          LeadRepository leads, VendorRepository vendors, UserRepository users,
                          ReferenceGenerator references) {
        this.projects = projects;
        this.stages = stages;
        this.budgetLines = budgetLines;
        this.updates = updates;
        this.subcontractors = subcontractors;
        this.certificates = certificates;
        this.clients = clients;
        this.leads = leads;
        this.vendors = vendors;
        this.users = users;
        this.references = references;
    }

    // ------------------------------------------------------------------ admin

    @Transactional(readOnly = true)
    public List<ProjectView> listAll() {
        return projects.findAllByOrderByCreatedAtDesc().stream().map(ProjectService::toView).toList();
    }

    @Transactional
    public ProjectView create(ProjectCreate in) {
        Client client = clients.findById(in.clientId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Client not found"));
        User mgr = in.siteManagerId() == null ? null
                : users.findById(in.siteManagerId()).filter(User::isActive)
                        .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Choose an active site manager"));

        Project p = new Project();
        p.setReference(references.next("PRJ", projects::existsByReference));
        p.setClient(client);
        p.setName(in.name().trim());
        p.setLocation(in.location().trim());
        p.setDescription(Text.clean(in.description()));
        p.setContractValue(in.contractValue());
        p.setContingencyPct(in.contingencyPct() != null ? in.contingencyPct() : new BigDecimal("10.00"));
        p.setStatus(ProjectStatus.PLANNING);
        p.setStartDate(in.startDate());
        p.setTargetEndDate(in.targetEndDate());
        p.setSiteManager(mgr);
        p = projects.save(p);
        seedDefaultStages(p);
        return toView(p);
    }

    @Transactional
    public ProjectView convertFromLead(Long leadId, ConvertLeadRequest in) {
        Lead lead = leads.findById(leadId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Lead not found"));
        if (lead.getStatus() != LeadStatus.WON) {
            throw new ApiException(HttpStatus.CONFLICT, "Only WON leads can be converted to a project");
        }
        if (projects.findBySourceLeadId(leadId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "This lead has already been converted to a project");
        }

        Client client;
        if (in.clientId() != null) {
            client = clients.findById(in.clientId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Client not found"));
        } else {
            Client c = new Client();
            c.setFullName(lead.getFullName());
            c.setEmail(lead.getEmail());
            c.setPhone(lead.getPhone());
            c.setClientType(lead.getClientType().name());
            c.setSourceLeadId(lead.getId());
            client = clients.save(c);
        }

        Project p = new Project();
        p.setReference(references.next("PRJ", projects::existsByReference));
        p.setClient(client);
        p.setSourceLeadId(lead.getId());
        String defaultName = Text.clean(in.projectName());
        p.setName(defaultName != null ? defaultName : lead.getFullName() + " - " + lead.getLocation());
        p.setLocation(lead.getLocation());
        p.setDescription(lead.getMessage());
        p.setContractValue(in.contractValue());
        p.setContingencyPct(new BigDecimal("10.00"));
        p.setStatus(ProjectStatus.PLANNING);
        p = projects.save(p);
        seedDefaultStages(p);
        return toView(p);
    }

    @Transactional(readOnly = true)
    public ProjectDetail detail(Long projectId) {
        Project p = find(projectId);
        return buildDetail(p);
    }

    @Transactional
    public ProjectView updateStatus(Long projectId, ProjectStatus status) {
        Project p = find(projectId);
        p.setStatus(status);
        return toView(projects.save(p));
    }

    @Transactional
    public StageView addStage(Long projectId, StageCreate in) {
        Project p = find(projectId);
        ProjectStage s = new ProjectStage();
        s.setProject(p);
        s.setName(in.name().trim());
        s.setSortOrder(in.sortOrder());
        s.setTargetDate(in.targetDate());
        s.setStatus(StageStatus.PENDING);
        return toStageView(stages.save(s));
    }

    @Transactional
    public StageView updateStageStatus(Long projectId, Long stageId, StageStatus status) {
        ProjectStage s = stages.findById(stageId)
                .filter(st -> st.getProject().getId().equals(projectId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stage not found"));
        s.setStatus(status);
        if (status == StageStatus.COMPLETED) {
            s.setCompletedAt(Instant.now());
        }
        return toStageView(stages.save(s));
    }

    @Transactional
    public BudgetLineView addBudgetLine(Long projectId, BudgetLineCreate in) {
        Project p = find(projectId);
        BudgetLine b = new BudgetLine();
        b.setProject(p);
        b.setCategory(in.category().trim());
        b.setDescription(in.description().trim());
        b.setEstimatedAmount(in.estimatedAmount());
        b.setActualAmount(in.actualAmount() != null ? in.actualAmount() : BigDecimal.ZERO);
        b = budgetLines.save(b);
        return new BudgetLineView(b.getId(), b.getCategory(), b.getDescription(), b.getEstimatedAmount(), b.getActualAmount());
    }

    @Transactional
    public SiteUpdateView addSiteUpdate(Long projectId, SiteUpdateCreate in, AuthUser actor) {
        Project p = find(projectId);
        ProjectStage stage = in.stageId() == null ? null
                : stages.findById(in.stageId()).filter(s -> s.getProject().getId().equals(projectId))
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stage not found"));
        User author = users.findById(actor.id()).orElse(null);

        SiteUpdate u = new SiteUpdate();
        u.setProject(p);
        u.setStage(stage);
        u.setAuthor(author);
        u.setTitle(in.title().trim());
        u.setNotes(in.notes().trim());
        u.setPhotoUrl(Text.clean(in.photoUrl()));
        u = updates.save(u);
        return new SiteUpdateView(u.getId(), stage == null ? null : stage.getId(),
                stage == null ? null : stage.getName(), author == null ? null : author.getFullName(),
                u.getTitle(), u.getNotes(), u.getPhotoUrl(), u.getCreatedAt());
    }

    @Transactional
    public SubcontractorView addSubcontractor(Long projectId, SubcontractorCreate in) {
        Project p = find(projectId);
        Vendor v = in.vendorId() == null ? null
                : vendors.findById(in.vendorId())
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor not found"));
        ProjectSubcontractor sub = new ProjectSubcontractor();
        sub.setProject(p);
        sub.setVendor(v);
        sub.setCompanyOrName(in.companyOrName().trim());
        sub.setTrade(in.trade().trim());
        sub.setPhone(Text.clean(in.phone()));
        sub.setAgreedAmount(in.agreedAmount());
        sub = subcontractors.save(sub);
        return new SubcontractorView(sub.getId(), v == null ? null : v.getId(),
                sub.getCompanyOrName(), sub.getTrade(), sub.getPhone(), sub.getAgreedAmount());
    }

    @Transactional
    public CertificateView issueCertificate(Long projectId, CertificateCreate in) {
        Project p = find(projectId);
        ProjectStage stage = in.stageId() == null ? null
                : stages.findById(in.stageId()).filter(s -> s.getProject().getId().equals(projectId))
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stage not found"));
        PaymentCertificate c = new PaymentCertificate();
        c.setProject(p);
        c.setStage(stage);
        c.setReference(references.next("CERT", certificates::existsByReference));
        c.setTitle(in.title().trim());
        c.setAmount(in.amount());
        c.setStatus(CertificateStatus.ISSUED);
        c = certificates.save(c);
        return toCertView(c);
    }

    @Transactional
    public CertificateView markCertificatePaid(Long projectId, Long certId) {
        PaymentCertificate c = certificates.findById(certId)
                .filter(pc -> pc.getProject().getId().equals(projectId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment certificate not found"));
        c.setStatus(CertificateStatus.PAID);
        c.setPaidAt(Instant.now());
        return toCertView(certificates.save(c));
    }

    // ------------------------------------------------------------------ client / landlord portal

    @Transactional(readOnly = true)
    public List<ProjectView> clientProjects(AuthUser clientUser) {
        return projects.findByClientUserIdOrderByCreatedAtDesc(clientUser.id()).stream()
                .map(ProjectService::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectDetail clientProjectDetail(AuthUser clientUser, Long projectId) {
        Project p = projects.findByIdAndClientUserId(projectId, clientUser.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Project not found"));
        return buildDetail(p);
    }

    // ------------------------------------------------------------------ helpers

    private void seedDefaultStages(Project p) {
        String[] names = {"Mobilisation & Deposit", "Site Execution", "Snagging & Handover"};
        for (int i = 0; i < names.length; i++) {
            ProjectStage s = new ProjectStage();
            s.setProject(p);
            s.setName(names[i]);
            s.setSortOrder(i + 1);
            s.setStatus(StageStatus.PENDING);
            stages.save(s);
        }
    }

    private Project find(Long id) {
        return projects.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Project not found"));
    }

    private ProjectDetail buildDetail(Project p) {
        List<StageView> stageViews = stages.findByProjectIdOrderBySortOrderAscIdAsc(p.getId()).stream()
                .map(ProjectService::toStageView).toList();
        List<BudgetLine> lines = budgetLines.findByProjectIdOrderByIdAsc(p.getId());
        List<BudgetLineView> lineViews = lines.stream()
                .map(b -> new BudgetLineView(b.getId(), b.getCategory(), b.getDescription(),
                        b.getEstimatedAmount(), b.getActualAmount()))
                .toList();
        BigDecimal totalEst = lines.stream().map(BudgetLine::getEstimatedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalAct = lines.stream().map(BudgetLine::getActualAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<SiteUpdateView> updateViews = updates.findByProjectIdOrderByCreatedAtDesc(p.getId()).stream()
                .map(u -> new SiteUpdateView(u.getId(),
                        u.getStage() == null ? null : u.getStage().getId(),
                        u.getStage() == null ? null : u.getStage().getName(),
                        u.getAuthor() == null ? null : u.getAuthor().getFullName(),
                        u.getTitle(), u.getNotes(), u.getPhotoUrl(), u.getCreatedAt()))
                .toList();

        List<SubcontractorView> subViews = subcontractors.findByProjectIdOrderByIdAsc(p.getId()).stream()
                .map(s -> new SubcontractorView(s.getId(),
                        s.getVendor() == null ? null : s.getVendor().getId(),
                        s.getCompanyOrName(), s.getTrade(), s.getPhone(), s.getAgreedAmount()))
                .toList();

        List<CertificateView> certViews = certificates.findByProjectIdOrderByIssuedAtDesc(p.getId()).stream()
                .map(ProjectService::toCertView)
                .toList();

        return new ProjectDetail(toView(p), stageViews, lineViews, updateViews, subViews, certViews, totalEst, totalAct);
    }

    private static ProjectView toView(Project p) {
        return new ProjectView(
                p.getId(), p.getReference(), p.getClient().getId(), p.getClient().getFullName(),
                p.getSourceLeadId(), p.getName(), p.getLocation(), p.getDescription(),
                p.getContractValue(), p.getContingencyPct(), p.getStatus(),
                p.getStartDate(), p.getTargetEndDate(),
                p.getSiteManager() == null ? null : p.getSiteManager().getId(),
                p.getSiteManager() == null ? null : p.getSiteManager().getFullName(),
                p.getCreatedAt()
        );
    }

    private static StageView toStageView(ProjectStage s) {
        return new StageView(s.getId(), s.getName(), s.getSortOrder(), s.getStatus(), s.getTargetDate(), s.getCompletedAt());
    }

    private static CertificateView toCertView(PaymentCertificate c) {
        return new CertificateView(c.getId(), c.getReference(),
                c.getStage() == null ? null : c.getStage().getId(),
                c.getStage() == null ? null : c.getStage().getName(),
                c.getTitle(), c.getAmount(), c.getStatus(), c.getIssuedAt(), c.getPaidAt());
    }
}
