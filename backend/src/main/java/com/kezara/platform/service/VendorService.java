package com.kezara.platform.service;

import com.kezara.platform.domain.Enums.RequestCategory;
import com.kezara.platform.domain.Vendor;
import com.kezara.platform.dto.Dtos.VendorCreate;
import com.kezara.platform.dto.Dtos.VendorView;
import com.kezara.platform.repo.VendorRepository;
import com.kezara.platform.util.PhoneNormalizer;
import com.kezara.platform.util.Text;
import com.kezara.platform.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class VendorService {

    private final VendorRepository vendors;

    public VendorService(VendorRepository vendors) {
        this.vendors = vendors;
    }

    @Transactional(readOnly = true)
    public List<VendorView> listAll(boolean activeOnly, RequestCategory trade) {
        List<Vendor> list;
        if (trade != null) {
            list = activeOnly ? vendors.findByActiveTrueAndTradeOrderByFullNameAsc(trade)
                    : vendors.findByTradeOrderByFullNameAsc(trade);
        } else {
            list = activeOnly ? vendors.findByActiveTrueOrderByFullNameAsc()
                    : vendors.findAllByOrderByFullNameAsc();
        }
        return list.stream().map(VendorView::from).toList();
    }

    @Transactional
    public VendorView create(VendorCreate in) {
        String phone = PhoneNormalizer.normalize(in.phone());
        if (phone == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a valid Kenyan phone number");
        }
        Vendor v = new Vendor();
        v.setFullName(in.fullName().trim());
        v.setCompanyName(Text.clean(in.companyName()));
        v.setTrade(in.trade());
        v.setPhone(phone);
        String email = Text.clean(in.email());
        v.setEmail(email == null ? null : email.toLowerCase());
        v.setNotes(Text.clean(in.notes()));
        return VendorView.from(vendors.save(v));
    }

    @Transactional
    public VendorView toggleActive(Long id) {
        Vendor v = vendors.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor not found"));
        v.setActive(!v.isActive());
        return VendorView.from(vendors.save(v));
    }
}
