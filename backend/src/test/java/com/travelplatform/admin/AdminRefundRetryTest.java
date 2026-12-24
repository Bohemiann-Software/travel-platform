package com.travelplatform.admin;

import com.travelplatform.controller.AdminController;
import com.travelplatform.service.AdminRefundRetry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AdminRefundRetryTest {
    @Test
    void missingGatewayCannotReportASuccessfulRetry() {
        var beans = new StaticListableBeanFactory();
        var controller = new AdminController(null, beans.getBeanProvider(AdminRefundRetry.class), null, null);
        assertThat(controller.retry(7).getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void aConfiguredPaymentWorkflowReceivesTheSelectedPaymentId() {
        var beans = new StaticListableBeanFactory();
        var retry = mock(AdminRefundRetry.class);
        beans.addBean("paymentRetry", retry);
        var controller = new AdminController(null, beans.getBeanProvider(AdminRefundRetry.class), null, null);
        assertThat(controller.retry(7).getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        verify(retry).retry(7);
    }
}
