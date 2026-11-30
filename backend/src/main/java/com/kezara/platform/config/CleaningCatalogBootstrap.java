package com.kezara.platform.config;

import com.kezara.platform.domain.CleaningServiceItem;
import com.kezara.platform.repo.ServiceCatalogRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/** Seeds default cleaning packages if service_catalog is empty. */
@Component
public class CleaningCatalogBootstrap implements ApplicationRunner {

    private final ServiceCatalogRepository catalog;

    public CleaningCatalogBootstrap(ServiceCatalogRepository catalog) {
        this.catalog = catalog;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (catalog.count() > 0) {
            return;
        }
        catalog.saveAll(List.of(
                item("STANDARD_CLEAN", "Standard Apartment Clean",
                        "Sweeping, mopping, kitchen surfaces, bathrooms, and dusting.",
                        new BigDecimal("2000.00"), new BigDecimal("500.00"), 120),
                item("DEEP_CLEAN", "Deep Clean",
                        "Full scrub including windows, appliances, grout, and cabinets.",
                        new BigDecimal("4000.00"), new BigDecimal("1000.00"), 240),
                item("MOVE_OUT_CLEAN", "Move-Out / Handover Clean",
                        "End-of-tenancy top-to-bottom clean ready for inspection.",
                        new BigDecimal("5500.00"), new BigDecimal("1200.00"), 300)
        ));
    }

    private static CleaningServiceItem item(String code, String name, String desc,
                                            BigDecimal base, BigDecimal perBed, int mins) {
        CleaningServiceItem s = new CleaningServiceItem();
        s.setCode(code);
        s.setName(name);
        s.setDescription(desc);
        s.setBasePrice(base);
        s.setPricePerBedroom(perBed);
        s.setDurationMinutes(mins);
        return s;
    }
}
