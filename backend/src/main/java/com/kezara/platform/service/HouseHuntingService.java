package com.kezara.platform.service;

import com.kezara.platform.domain.Enums.TenancyStatus;
import com.kezara.platform.domain.Property;
import com.kezara.platform.domain.PropertyUnit;
import com.kezara.platform.dto.Dtos.HouseHuntingListing;
import com.kezara.platform.dto.Dtos.PropertyMediaView;
import com.kezara.platform.repo.PropertyMediaRepository;
import com.kezara.platform.repo.PropertyRepository;
import com.kezara.platform.repo.PropertyUnitRepository;
import com.kezara.platform.repo.TenancyRepository;
import com.kezara.platform.util.Text;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
public class HouseHuntingService {

    private final PropertyRepository properties;
    private final PropertyUnitRepository units;
    private final TenancyRepository tenancies;
    private final PropertyMediaRepository mediaRepo;

    public HouseHuntingService(PropertyRepository properties, PropertyUnitRepository units,
                               TenancyRepository tenancies, PropertyMediaRepository mediaRepo) {
        this.properties = properties;
        this.units = units;
        this.tenancies = tenancies;
        this.mediaRepo = mediaRepo;
    }

    @Transactional(readOnly = true)
    public List<HouseHuntingListing> search(String county, BigDecimal maxRent, String q) {
        String countyFilter = Text.clean(county);
        String textFilter = Text.clean(q);
        List<HouseHuntingListing> results = new ArrayList<>();

        for (Property p : properties.findAllByOrderByNameAsc()) {
            if (!p.getClient().isActive() || !p.isListingConfirmed()) {
                continue;
            }
            if (countyFilter != null && !p.getCounty().equalsIgnoreCase(countyFilter)) {
                continue;
            }
            List<PropertyMediaView> allPropMedia = mediaRepo.findByPropertyIdOrderByCreatedAtAsc(p.getId()).stream()
                    .map(PropertyMediaView::from)
                    .toList();

            for (PropertyUnit u : units.findByPropertyIdOrderByUnitNumberAsc(p.getId())) {
                if (!u.isActive() || !u.isListedForRent()) {
                    continue;
                }
                if (tenancies.existsByUnitIdAndStatus(u.getId(), TenancyStatus.ACTIVE)) {
                    continue;
                }
                if (maxRent != null && (u.getMonthlyRent() == null || u.getMonthlyRent().compareTo(maxRent) > 0)) {
                    continue;
                }
                if (textFilter != null) {
                    String hay = (p.getName() + " " + p.getAddress() + " " + p.getCounty() + " "
                            + u.getUnitNumber() + " " + (u.getUnitType() != null ? u.getUnitType() : "")).toLowerCase();
                    if (!hay.contains(textFilter.toLowerCase())) {
                        continue;
                    }
                }
                List<PropertyMediaView> unitMedia = new ArrayList<>();
                allPropMedia.stream().filter(m -> u.getId().equals(m.unitId())).forEach(unitMedia::add);
                allPropMedia.stream().filter(m -> m.unitId() == null).forEach(unitMedia::add);
                results.add(new HouseHuntingListing(
                        u.getId(), p.getId(), p.getName(), p.getAddress(), p.getCounty(),
                        p.getSegment(), u.getUnitNumber(), u.getFloorLabel(), u.getUnitType(),
                        u.getMonthlyRent(), p.getLatitude(), p.getLongitude(), unitMedia
                ));
            }
        }
        return results;
    }
}
