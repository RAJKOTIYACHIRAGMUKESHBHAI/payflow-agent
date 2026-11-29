package com.payflow.repository;

import com.payflow.entity.Client;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ClientRepository extends JpaRepository<Client, Long> {
    Optional<Client> findByEmailAndUserId(String email, Long userId);
    Optional<Client> findByIdAndUserId(Long id, Long userId);
    Optional<Client> findByNameIgnoreCaseAndUserId(String name, Long userId);
    boolean existsByIdAndUserId(Long id, Long userId);
    List<Client> findAllByUserId(Long userId);
}
