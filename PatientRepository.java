package com.smartclinic.repository;

import com.smartclinic.model.Patient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PatientRepository extends JpaRepository<Patient, Long> {

    /**
     * Find a patient by their email address.
     */
    Optional<Patient> findByEmail(String email);

    /**
     * Find a patient by either email address or phone number.
     */
    Optional<Patient> findByEmailOrPhone(String email, String phone);

    /**
     * Check whether a patient already exists with the given email address.
     */
    boolean existsByEmail(String email);

    /**
     * Check whether a patient already exists with the given phone number.
     */
    boolean existsByPhone(String phone);

    /**
     * Search patients whose name contains the given substring (case-insensitive).
     */
    List<Patient> findByNameContainingIgnoreCase(String name);
}
