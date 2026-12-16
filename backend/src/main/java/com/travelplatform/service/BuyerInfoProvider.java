package com.travelplatform.service;

import com.travelplatform.config.PaymentProperties;
import com.travelplatform.entity.User;
import com.travelplatform.service.gateway.model.BuyerInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Builds the buyer data the payment gateway requires from the traveller's profile. A field the profile does
 * not have yet is filled with the fixed demo value from {@code payment.demo-buyer.*}.
 */
@Service
@RequiredArgsConstructor
public class BuyerInfoProvider {

    private final PaymentProperties properties;

    public BuyerInfo buyerFor(User user) {
        PaymentProperties.DemoBuyer demo = properties.getDemoBuyer();
        return new BuyerInfo(String.valueOf(user.getId()), user.getFirstName(), user.getLastName(),
                orDemo(user.getIdentityNumber(), demo.getIdentityNumber()), user.getEmail(),
                orDemo(user.getPhoneNumber(), demo.getGsmNumber()),
                orDemo(user.getAddress(), demo.getAddress()),
                orDemo(user.getCity(), demo.getCity()),
                orDemo(user.getCountry(), demo.getCountry()));
    }

    private static String orDemo(String own, String demo) {
        return own == null || own.isBlank() ? demo : own;
    }
}
