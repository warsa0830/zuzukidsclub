package com.blockparty.toys.repository;
import com.blockparty.toys.model.BankAccount;
import org.springframework.data.jpa.repository.JpaRepository;
public interface BankAccountRepository extends JpaRepository<BankAccount, Long> {}
