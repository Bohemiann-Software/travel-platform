package com.travelplatform.service;

import com.travelplatform.config.PaymentProperties;
import com.travelplatform.entity.User;
import com.travelplatform.service.gateway.model.BuyerInfo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * iyzico needs national ID, phone, address, city and country for the buyer. The traveller enters these in
 * their profile; a field that is still empty falls back to the demo value (payment.demo-buyer.*).
 */
class BuyerInfoProviderTest {

    private final PaymentProperties properties = new PaymentProperties();
    private final BuyerInfoProvider provider = new BuyerInfoProvider(properties);

    private User user(String phoneNumber) {
        User user = User.builder()
                .email("ada@example.com")
                .firstName("Ada")
                .lastName("Lovelace")
                .phoneNumber(phoneNumber)
                .build();
        user.setId(42L);
        return user;
    }

    @Test
    @DisplayName("id, name, surname and e-mail come from the user")
    void identityComesFromTheUser() {
        BuyerInfo buyer = provider.buyerFor(user("+905551112233"));

        assertThat(buyer.id()).isEqualTo("42");
        assertThat(buyer.name()).isEqualTo("Ada");
        assertThat(buyer.surname()).isEqualTo("Lovelace");
        assertThat(buyer.email()).isEqualTo("ada@example.com");
    }

    @Test
    @DisplayName("the phone number is the user's own when there is one")
    void phone_fromTheUser() {
        BuyerInfo buyer = provider.buyerFor(user("+905551112233"));

        assertThat(buyer.gsmNumber()).isEqualTo("+905551112233");
    }

    @Test
    @DisplayName("the phone number is the demo value when the user has none or a blank one")
    void phone_fallsBackToTheDemoValue() {
        assertThat(provider.buyerFor(user(null)).gsmNumber())
                .isEqualTo(properties.getDemoBuyer().getGsmNumber());
        assertThat(provider.buyerFor(user("   ")).gsmNumber())
                .isEqualTo(properties.getDemoBuyer().getGsmNumber());
    }

    @Test
    @DisplayName("national ID, address, city and country are the user's own when the profile has them")
    void billingFields_comeFromTheUser() {
        User user = user("+905551112233");
        user.setIdentityNumber("10000000146");
        user.setAddress("Bagdat Cad. No:1");
        user.setCity("Izmir");
        user.setCountry("Turkiye");

        BuyerInfo buyer = provider.buyerFor(user);

        assertThat(buyer.identityNumber()).isEqualTo("10000000146");
        assertThat(buyer.address()).isEqualTo("Bagdat Cad. No:1");
        assertThat(buyer.city()).isEqualTo("Izmir");
        assertThat(buyer.country()).isEqualTo("Turkiye");
    }

    @Test
    @DisplayName("national ID, address, city and country are the demo values when the profile is empty")
    void otherFields_areDemoValues() {
        BuyerInfo buyer = provider.buyerFor(user("+905551112233"));

        assertThat(buyer.identityNumber()).isEqualTo(properties.getDemoBuyer().getIdentityNumber());
        assertThat(buyer.address()).isEqualTo(properties.getDemoBuyer().getAddress());
        assertThat(buyer.city()).isEqualTo(properties.getDemoBuyer().getCity());
        assertThat(buyer.country()).isEqualTo(properties.getDemoBuyer().getCountry());
    }

    @Test
    @DisplayName("every demo value has a default, so the app runs without any payment.demo-buyer.* setting")
    void demoValues_haveDefaults() {
        PaymentProperties.DemoBuyer demo = properties.getDemoBuyer();

        assertThat(demo.getIdentityNumber()).isNotBlank();
        assertThat(demo.getGsmNumber()).isNotBlank();
        assertThat(demo.getAddress()).isNotBlank();
        assertThat(demo.getCity()).isNotBlank();
        assertThat(demo.getCountry()).isNotBlank();
    }
}
