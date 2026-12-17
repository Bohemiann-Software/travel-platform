package com.travelplatform.service.gateway.model;

/**
 * The buyer as the payment gateway wants it. The same address is used for registration, billing and
 * shipping (a booking is a virtual item, nothing is shipped).
 */
public record BuyerInfo(String id, String name, String surname, String identityNumber, String email,
                        String gsmNumber, String address, String city, String country) {
}
