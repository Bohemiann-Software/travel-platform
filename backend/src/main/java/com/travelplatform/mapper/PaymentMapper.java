package com.travelplatform.mapper;

import com.travelplatform.dto.response.PaymentResponse;
import com.travelplatform.dto.response.PaymentStartResponse;
import com.travelplatform.entity.Payment;
import org.springframework.stereotype.Component;

@Component
public class PaymentMapper {

    public PaymentResponse toResponse(Payment payment) {
        return new PaymentResponse(payment.getId(), payment.getBookingId(), payment.getStatus(),
                payment.getAmount(), payment.getCurrency(), payment.getPaidAt());
    }

    public PaymentStartResponse toStartResponse(Payment payment, String paymentPageUrl) {
        return new PaymentStartResponse(payment.getId(), payment.getStatus(), paymentPageUrl);
    }
}
