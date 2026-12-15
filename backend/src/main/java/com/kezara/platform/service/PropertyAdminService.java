package com.kezara.platform.service;

import com.kezara.platform.domain.*;
import com.kezara.platform.domain.Enums.RentCollectionMethod;
import com.kezara.platform.domain.Enums.Role;
import com.kezara.platform.domain.Enums.TenancyStatus;
import com.kezara.platform.domain.Enums.TokenPurpose;
import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.repo.*;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.util.PhoneNormalizer;
import com.kezara.platform.util.Text;
import com.kezara.platform.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class PropertyAdminService {

    private final ClientRepository clients;
    private final PropertyRepository properties;
    private final PropertyUnitRepository units;
    private final TenancyRepository tenancies;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final PasswordTokenService tokenService;
    private final boolean returnInviteToken;

    public PropertyAdminService(ClientRepository clients, PropertyRepository properties,
                                PropertyUnitRepository units, TenancyRepository tenancies,
                                UserRepository users, PasswordEncoder encoder,
                                PasswordTokenService tokenService,
                                @Value("${kezara.dev.return-invite-token:false}") boolean returnInviteToken) {
        this.clients = clients;
        this.properties = properties;
        this.units = units;
        this.tenancies = tenancies;
        this.users = users;
        this.encoder = encoder;
        this.tokenService = tokenService;
        this.returnInviteToken = returnInviteToken;
    }

    // ------------------------------------------------------------------ clients (owners)

    @Transactional(readOnly = true)
    public List<ClientView> listClients() {
        return clients.findAllByOrderByFullNameAsc().stream()
                .map(c -> ClientView.from(c, null))
                .toList();
    }

    @Transactional
    public ClientView createClient(ClientCreate in, AuthUser actor) {
        String phone = PhoneNormalizer.normalize(in.phone());
        if (phone == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a valid Kenyan phone number");
        }
        String email = Text.clean(in.email());
        if (email != null) {
            email = email.toLowerCase();
        }
        if (in.createLogin() && email == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Email is required to create a landlord login");
        }

        User ownerUser = null;
        String inviteToken = null;
        if (in.createLogin()) {
            if (users.existsByEmailIgnoreCase(email)) {
                throw new ApiException(HttpStatus.CONFLICT, "A user with that email already exists");
            }
            User creator = users.findById(actor.id()).orElse(null);
            ownerUser = new User();
            ownerUser.setFullName(in.fullName().trim());
            ownerUser.setEmail(email);
            ownerUser.setPhone(phone);
            ownerUser.setRole(Role.LANDLORD);
            ownerUser.setPasswordHash(encoder.encode(UUID.randomUUID().toString()));
            ownerUser.setCreatedBy(creator);
            ownerUser = users.save(ownerUser);
            String raw = tokenService.issue(ownerUser, TokenPurpose.INVITE, creator);
            if (returnInviteToken) {
                inviteToken = raw;
            }
        }

        Client c = new Client();
        c.setFullName(in.fullName().trim());
        c.setCompanyName(Text.clean(in.companyName()));
        c.setEmail(email);
        c.setPhone(phone);
        String type = Text.clean(in.clientType());
        c.setClientType(type == null ? "LANDLORD" : type.toUpperCase());
        applyRentCollection(c, in.rentCollectionMethod(), in.paybillOrTill(), in.accountFormat(), false);
        c.setSourceLeadId(in.sourceLeadId());
        c.setUser(ownerUser);
        return ClientView.from(clients.save(c), inviteToken);
    }

    @Transactional
    public ClientView resendClientInvite(Long clientId, AuthUser actor) {
        Client c = clients.findById(clientId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Client not found"));
        if (c.getUser() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "This owner does not have a portal login");
        }
        User creator = users.findById(actor.id()).orElse(null);
        String raw = tokenService.issue(c.getUser(), TokenPurpose.INVITE, creator);
        return ClientView.from(c, returnInviteToken ? raw : null);
    }

    @Transactional
    public ClientView terminateClient(Long clientId) {
        Client c = clients.findById(clientId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Client not found"));
        c.setActive(false);
        c.setTerminatedAt(Instant.now());
        if (c.getUser() != null) {
            User u = c.getUser();
            u.setActive(false);
            users.save(u);
        }
        // End any active tenancies on this client's properties
        for (Property p : properties.findByClientIdOrderByNameAsc(c.getId())) {
            for (Tenancy t : tenancies.findByUnitPropertyIdOrderByStartDateDesc(p.getId())) {
                if (t.getStatus() == TenancyStatus.ACTIVE) {
                    t.setStatus(TenancyStatus.ENDED);
                    t.setEndDate(LocalDate.now());
                    tenancies.save(t);
                    User tenant = t.getTenant();
                    if (!tenancies.existsByTenantIdAndStatus(tenant.getId(), TenancyStatus.ACTIVE)) {
                        tenant.setActive(false);
                        users.save(tenant);
                    }
                }
            }
        }
        return ClientView.from(clients.save(c), null);
    }

    // ------------------------------------------------------------------ properties

    @Transactional(readOnly = true)
    public List<PropertyView> listProperties() {
        return properties.findAllByOrderByNameAsc().stream().map(PropertyView::from).toList();
    }

    @Transactional
    public PropertyView createProperty(PropertyCreate in) {
        Client client = clients.findById(in.clientId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Client not found"));
        Property p = new Property();
        p.setClient(client);
        p.setName(in.name().trim());
        p.setAddress(in.address().trim());
        p.setCounty(in.county().trim());
        p.setSegment(in.segment());
        p.setUnitCount(in.unitCount());
        p.setPaybillOrTill(client.getPaybillOrTill());
        p.setAccountFormat(client.getAccountFormat());
        return PropertyView.from(properties.save(p));
    }

    @Transactional(readOnly = true)
    public RentCollectionView getLandlordRentCollection(AuthUser landlord) {
        Client client = clients.findByUserId(landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Landlord profile not found"));
        return new RentCollectionView(client.getRentCollectionMethod(), client.getPaybillOrTill(), client.getAccountFormat());
    }

    @Transactional
    public RentCollectionView updateLandlordRentCollection(AuthUser landlord, RentCollectionUpdate in) {
        Client client = clients.findByUserId(landlord.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Landlord profile not found"));
        String previousPaybill = client.getPaybillOrTill();
        applyRentCollection(client, in.rentCollectionMethod(), in.paybillOrTill(), in.accountFormat(), true);
        clients.save(client);

        for (Property prop : properties.findByClientUserIdOrderByNameAsc(landlord.id())) {
            if (prop.getPaybillOrTill() == null || prop.getPaybillOrTill().equals(previousPaybill)) {
                prop.setPaybillOrTill(client.getPaybillOrTill());
                prop.setAccountFormat(client.getAccountFormat());
                properties.save(prop);
            }
        }
        return new RentCollectionView(client.getRentCollectionMethod(), client.getPaybillOrTill(), client.getAccountFormat());
    }

    private static void applyRentCollection(Client client, RentCollectionMethod method,
                                            String rawNumber, String rawAccount, boolean required) {
        String number = Text.clean(rawNumber);
        String account = Text.clean(rawAccount);
        if (method == null) {
            if (required) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a rent collection payment method");
            }
            if (number == null && account == null) {
                client.setRentCollectionMethod(null);
                client.setPaybillOrTill(null);
                client.setAccountFormat(null);
                return;
            }
            // Backwards-compatible fallback when only a number/paybill was supplied
            method = account != null ? RentCollectionMethod.PAYBILL : RentCollectionMethod.TILL;
        }
        if (number == null) {
            String label = switch (method) {
                case PAYBILL -> "Business No";
                case TILL -> "Till No";
                case PHONE -> "M-Pesa Phone Number";
            };
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter the " + label);
        }
        if (method == RentCollectionMethod.PAYBILL && account == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter the Account Number for Paybill");
        }
        if (method == RentCollectionMethod.PHONE) {
            String normalized = PhoneNormalizer.normalize(number);
            if (normalized == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a valid Kenyan phone number");
            }
            number = normalized;
        }
        client.setRentCollectionMethod(method);
        client.setPaybillOrTill(number);
        client.setAccountFormat(method == RentCollectionMethod.PAYBILL ? account : null);
    }

    @Transactional
    public PropertyView updateLocation(Long propertyId, PropertyLocationUpdate in) {
        Property p = properties.findById(propertyId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Property not found"));
        p.setLatitude(in.latitude());
        p.setLongitude(in.longitude());
        return PropertyView.from(properties.save(p));
    }

    // ------------------------------------------------------------------ units

    @Transactional(readOnly = true)
    public List<UnitView> listUnits(Long propertyId) {
        Property property = properties.findById(propertyId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Property not found"));
        List<Tenancy> propTenancies = tenancies.findByUnitPropertyIdOrderByStartDateDesc(property.getId());
        return units.findByPropertyIdOrderByUnitNumberAsc(property.getId()).stream().map(u -> {
            Tenancy active = propTenancies.stream()
                    .filter(t -> t.getUnit().getId().equals(u.getId()) && t.getStatus() == TenancyStatus.ACTIVE)
                    .findFirst().orElse(null);
            return new UnitView(u.getId(), property.getId(), property.getName(), u.getUnitNumber(),
                    u.getFloorLabel(), u.getUnitType(), u.getMonthlyRent(), u.isActive(), u.isListedForRent(),
                    active == null ? null : active.getTenant().getFullName(),
                    active == null ? null : active.getId());
        }).toList();
    }

    @Transactional
    public UnitView createUnit(Long propertyId, UnitCreate in) {
        Property property = properties.findById(propertyId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Property not found"));
        String unitNo = in.unitNumber().trim();
        if (units.existsByPropertyIdAndUnitNumberIgnoreCase(propertyId, unitNo)) {
            throw new ApiException(HttpStatus.CONFLICT, "Unit " + unitNo + " already exists in this property");
        }
        PropertyUnit u = new PropertyUnit();
        u.setProperty(property);
        u.setUnitNumber(unitNo);
        u.setFloorLabel(Text.clean(in.floorLabel()));
        u.setUnitType(Text.clean(in.unitType()));
        u.setMonthlyRent(in.monthlyRent());
        u = units.save(u);
        return new UnitView(u.getId(), property.getId(), property.getName(), u.getUnitNumber(),
                u.getFloorLabel(), u.getUnitType(), u.getMonthlyRent(), u.isActive(), u.isListedForRent(), null, null);
    }

    @Transactional
    public UnitView toggleUnitListing(Long propertyId, Long unitId) {
        PropertyUnit u = units.findById(unitId)
                .filter(unit -> unit.getProperty().getId().equals(propertyId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Unit not found"));
        boolean next = !u.isListedForRent();
        if (next && tenancies.existsByUnitIdAndStatus(u.getId(), TenancyStatus.ACTIVE)) {
            throw new ApiException(HttpStatus.CONFLICT, "Occupied units cannot be listed for house hunting");
        }
        u.setListedForRent(next);
        u = units.save(u);
        return new UnitView(u.getId(), u.getProperty().getId(), u.getProperty().getName(), u.getUnitNumber(),
                u.getFloorLabel(), u.getUnitType(), u.getMonthlyRent(), u.isActive(), u.isListedForRent(), null, null);
    }

    /** CSV columns: unitNumber,floorLabel,unitType,monthlyRent (header optional). */
    @Transactional
    public UnitImportResult importUnitsCsv(Long propertyId, String csv) {
        Property property = properties.findById(propertyId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Property not found"));
        int created = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();
        String[] lines = csv.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            if (i == 0 && line.toLowerCase().startsWith("unit")) continue; // header row
            String[] cols = line.split(",", -1);
            String unitNo = cols[0].trim();
            if (unitNo.isEmpty()) {
                errors.add("Line " + (i + 1) + ": missing unit number");
                continue;
            }
            if (units.existsByPropertyIdAndUnitNumberIgnoreCase(propertyId, unitNo)) {
                skipped++;
                continue;
            }
            PropertyUnit u = new PropertyUnit();
            u.setProperty(property);
            u.setUnitNumber(unitNo.length() > 30 ? unitNo.substring(0, 30) : unitNo);
            if (cols.length > 1) u.setFloorLabel(Text.clean(cols[1]));
            if (cols.length > 2) u.setUnitType(Text.clean(cols[2]));
            if (cols.length > 3 && !cols[3].trim().isEmpty()) {
                try {
                    u.setMonthlyRent(new BigDecimal(cols[3].trim()));
                } catch (NumberFormatException ex) {
                    errors.add("Line " + (i + 1) + ": invalid rent '" + cols[3].trim() + "'");
                    continue;
                }
            }
            units.save(u);
            created++;
        }
        return new UnitImportResult(created, skipped, errors);
    }

    // ------------------------------------------------------------------ tenancies

    @Transactional(readOnly = true)
    public List<TenancyView> listTenanciesByProperty(Long propertyId) {
        if (!properties.existsById(propertyId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Property not found");
        }
        return tenancies.findByUnitPropertyIdOrderByStartDateDesc(propertyId).stream()
                .map(t -> PortalService.toTenancyView(t, null))
                .toList();
    }
}
