package com.blockparty.toys.repository;
import com.blockparty.toys.model.Purchase;
import org.springframework.data.jpa.repository.JpaRepository;
public interface PurchaseRepository extends JpaRepository<Purchase, Long> {}
