package com.blockparty.toys.repository;
import com.blockparty.toys.model.Transfer;
import org.springframework.data.jpa.repository.JpaRepository;
public interface TransferRepository extends JpaRepository<Transfer, Long> {}
