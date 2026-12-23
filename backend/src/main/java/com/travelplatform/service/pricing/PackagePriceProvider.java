package com.travelplatform.service.pricing;

import com.travelplatform.dto.request.CreateBookingRequest;
import com.travelplatform.entity.BookingItemType;
import com.travelplatform.entity.TravelPackage;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.repository.TravelPackageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Set;

/** Provides an initial package quote; the final price is calculated under the package capacity lock. */
@Component
@RequiredArgsConstructor
public class PackagePriceProvider implements PriceProvider {

    private final TravelPackageRepository travelPackageRepository;

    @Override
    public Set<BookingItemType> itemTypes() {
        return EnumSet.of(BookingItemType.PACKAGE);
    }

    @Override
    public Quote quote(CreateBookingRequest request) {
        TravelPackage travelPackage = travelPackageRepository.findByIdAndActiveTrue(request.getPackageId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Package not found with id: " + request.getPackageId()));
        BigDecimal total = travelPackage.effectivePricePerPerson()
                .multiply(BigDecimal.valueOf(request.getTravelerCount()));
        return new Quote(total, travelPackage.getCurrency());
    }
}
