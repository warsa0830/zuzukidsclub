package com.blockparty.toys.payment;

import com.blockparty.toys.model.Order;
import org.springframework.http.HttpHeaders;
import java.util.Optional;

/** One class per payment company. To add a gateway, implement this and mark it @Component; nothing else changes. */
public interface PaymentGateway {
    record Link(String url, String ref) {}
    record Paid(String orderId, String ref, double rupees) {}

    String code();                 // lower case, used in PAYMENT_PROVIDER and the webhook address
    boolean configured();          // true when its keys are set
    Link create(Order order, String returnUrl, String notifyUrl);
    /** Must reject a bad signature by throwing. Empty means "not a successful payment". */
    Optional<Paid> webhook(HttpHeaders headers, String body) throws Exception;
    /** Asks the gateway about one link. Throws if it cannot tell. */
    Optional<Paid> status(Order order);
}
