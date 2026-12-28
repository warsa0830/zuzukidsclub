package com.blockparty.toys.repository;

import com.blockparty.toys.model.Order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.time.Instant;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, String> {
    /** Reads one order and locks its row until the transaction ends, so payment, cancel and expiry cannot overwrite each other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Order> findWithLockById(String id);
    List<Order> findByStatusAndCreatedAtBefore(String status, Instant before);
    List<Order> findAllByOrderByCreatedAtDesc();
    List<Order> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<Order> findTop20ByStatusInOrderByCreatedAtDesc(Collection<String> statuses);
    long countByStatusIn(Collection<String> statuses);
    long countByCouponCodeAndStatusNot(String couponCode, String status);
    long countByUserIdAndCouponCodeAndStatusNot(Long userId, String couponCode, String status);
    long countByUserIdAndStatusIn(Long userId, Collection<String> statuses);
    Optional<Order> findFirstByTrackingNo(String trackingNo);
    List<Order> findTop100ByStatusAndShipmentIdIsNotNullAndTrackingNoIsNotNull(String status);
}
