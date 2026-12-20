package com.travelplatform.entity;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class TravelPackageDiscountTest {

    private static TravelPackage priced(String price, Short discount) {
        TravelPackage travelPackage = new TravelPackage();
        travelPackage.setPricePerPerson(new BigDecimal(price));
        travelPackage.setDiscountPercent(discount);
        return travelPackage;
    }

    @Test
    void takesTheDiscountOffThePrice() {
        assertThat(priced("540.00", (short) 10).effectivePricePerPerson()).isEqualByComparingTo("486.00");
        assertThat(priced("99.99", (short) 15).effectivePricePerPerson()).isEqualByComparingTo("84.99");
    }

    @Test
    void keepsThePriceWithoutADiscount() {
        assertThat(priced("540.00", null).effectivePricePerPerson()).isEqualByComparingTo("540.00");
        assertThat(priced("540.00", (short) 0).effectivePricePerPerson()).isEqualByComparingTo("540.00");
    }
}
