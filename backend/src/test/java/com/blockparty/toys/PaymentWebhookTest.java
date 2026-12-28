package com.blockparty.toys;

import com.blockparty.toys.model.Order;
import com.blockparty.toys.payment.PaymentGateway;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.service.NotifyService;
import com.blockparty.toys.service.PaymentService;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentWebhookTest {
    @Test
    void paymentOnCancelledOrderIsFlaggedForRefund() {
        PaymentGateway g = mock(PaymentGateway.class);
        when(g.code()).thenReturn("razorpay");
        OrderRepository repo = mock(OrderRepository.class);
        Order o = new Order();
        o.status = "CANCELLED";
        o.total = 500;
        when(repo.findWithLockById("AB12")).thenReturn(Optional.of(o));

        new PaymentService(List.of(g), repo, mock(NotifyService.class), "razorpay")
            .record(new PaymentGateway.Paid("AB12", "x", 500));

        assertTrue(o.refundDue);
    }
}
