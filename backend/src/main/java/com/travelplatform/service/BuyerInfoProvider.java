package com.travelplatform.service;

import com.travelplatform.config.PaymentProperties;
import com.travelplatform.entity.User;
import com.travelplatform.service.gateway.model.BuyerInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Builds the buyer data the payment gateway requires. We only hold name, e-mail and an optional phone, so
 * national ID, address, city and country (and the phone when empty) are fixed demo values from
 * {@code payment.demo-buyer.*}. The payment code does not know that: when real data is collected at sign
 * up, only this class changes.
 */
@Service
@RequiredArgsConstructor
public class BuyerInfoProvider {

    private final PaymentProperties properties;

    public BuyerInfo buyerFor(User user) {
        PaymentProperties.DemoBuyer demo = properties.getDemoBuyer();
        String phone = user.getPhoneNumber() == null || user.getPhoneNumber().isBlank()
                ? demo.getGsmNumber()
                : user.getPhoneNumber();
        return new BuyerInfo(String.valueOf(user.getId()), user.getFirstName(), user.getLastName(),
                demo.getIdentityNumber(), user.getEmail(), phone,
                demo.getAddress(), demo.getCity(), demo.getCountry());
    }
}
