package com.smartclinic.service;

import com.smartclinic.model.Appointment;
import com.smartclinic.model.Appointment.AppointmentStatus;
import com.smartclinic.model.Doctor;
import com.smartclinic.repository.AppointmentRepository;
import com.smartclinic.repository.DoctorRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class DoctorService {

    private final DoctorRepository doctorRepository;
    private final AppointmentRepository appointmentRepository;
    private final TokenService tokenService;
    private final PasswordEncoder passwordEncoder;

    public DoctorService(
            DoctorRepository doctorRepository,
            AppointmentRepository appointmentRepository,
            TokenService tokenService,
            PasswordEncoder passwordEncoder) {
        this.doctorRepository = doctorRepository;
        this.appointmentRepository = appointmentRepository;
        this.tokenService = tokenService;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Retrieve all doctors.
     */
    @Transactional(readOnly = true)
    public List<Doctor> getDoctors() {
        return doctorRepository.findAll();
    }

    /**
     * Save a new doctor in the database after checking for duplicate email.
     * Returns 1 on success, -1 if email already exists, 0 on error.
     */
    @Transactional
    public int saveDoctor(Doctor doctor) {
        try {
            if (doctor == null || doctor.getEmail() == null) {
                return 0;
            }
            if (doctorRepository.findByEmail(doctor.getEmail().trim()).isPresent()) {
                return -1;
            }
            if (doctor.getPasswordHash() != null && !doctor.getPasswordHash().isBlank()) {
                doctor.setPasswordHash(passwordEncoder.encode(doctor.getPasswordHash()));
            }
            if (doctor.getIsActive() == null) {
                doctor.setIsActive(true);
            }
            doctorRepository.save(doctor);
            return 1;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Update an existing doctor record.
     * Returns 1 on success, -1 if doctor not found, 0 on error.
     */
    @Transactional
    public int updateDoctor(Doctor doctor) {
        try {
            if (doctor == null || doctor.getId() == null) {
                return 0;
            }
            Optional<Doctor> existingOpt = doctorRepository.findById(doctor.getId());
            if (existingOpt.isEmpty()) {
                return -1;
            }

            Doctor existing = existingOpt.get();
            existing.setName(doctor.getName());
            existing.setSpecialty(doctor.getSpecialty());
            existing.setEmail(doctor.getEmail());
            existing.setPhone(doctor.getPhone());

            if (doctor.getAvailableTimes() != null) {
                existing.setAvailableTimes(doctor.getAvailableTimes());
            }
            if (doctor.getIsActive() != null) {
                existing.setIsActive(doctor.getIsActive());
            }
            if (doctor.getPasswordHash() != null && !doctor.getPasswordHash().isBlank()) {
                existing.setPasswordHash(passwordEncoder.encode(doctor.getPasswordHash()));
            }

            doctorRepository.save(existing);
            return 1;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Delete or deactivate a doctor by ID.
     * Returns 1 on success, -1 if doctor not found, 0 on error.
     */
    @Transactional
    public int deleteDoctor(Long id) {
        try {
            if (id == null) {
                return 0;
            }
            Optional<Doctor> existingOpt = doctorRepository.findById(id);
            if (existingOpt.isEmpty()) {
                return -1;
            }
            doctorRepository.deleteById(id);
            return 1;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Authenticate doctor credentials and return a signed JWT token.
     */
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, String>> validateDoctor(String email, String password) {
        Map<String, String> response = new HashMap<>();

        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            response.put("message", "Email and password are required");
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }

        Optional<Doctor> doctorOpt = doctorRepository.findByEmail(email.trim());
        if (doctorOpt.isEmpty()) {
            response.put("message", "Invalid email or password");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }

        Doctor doctor = doctorOpt.get();
        if (Boolean.FALSE.equals(doctor.getIsActive())
                || !passwordEncoder.matches(password, doctor.getPasswordHash())) {
            response.put("message", "Invalid email or password");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }

        String token = tokenService.generateToken(doctor.getEmail());
        response.put("message", "Login successful");
        response.put("token", token);
        response.put("doctorId", String.valueOf(doctor.getId()));
        response.put("name", doctor.getName());
        return ResponseEntity.ok(response);
    }

    /**
     * Get available time slots for a doctor on a given date, excluding already-booked slots.
     */
    @Transactional(readOnly = true)
    public List<String> getDoctorAvailability(Long doctorId, LocalDate date) {
        Optional<Doctor> doctorOpt = doctorRepository.findById(doctorId);
        if (doctorOpt.isEmpty() || Boolean.FALSE.equals(doctorOpt.get().getIsActive())) {
            return List.of();
        }

        Doctor doctor = doctorOpt.get();
        List<String> configuredSlots = doctor.getAvailableTimes() != null
                ? new ArrayList<>(doctor.getAvailableTimes())
                : new ArrayList<>();

        LocalDateTime startOfDay = date.atStartOfDay();
        LocalDateTime endOfDay = date.atTime(LocalTime.MAX);

        List<Appointment> bookedAppointments = appointmentRepository
                .findByDoctorIdAndAppointmentTimeBetween(doctorId, startOfDay, endOfDay);

        Set<LocalTime> bookedTimes = bookedAppointments.stream()
                .filter(app -> app.getStatus() != AppointmentStatus.CANCELLED)
                .map(app -> app.getAppointmentTime().toLocalTime())
                .collect(Collectors.toSet());

        return configuredSlots.stream()
                .filter(slot -> {
                    try {
                        LocalTime parsedSlot = LocalTime.parse(slot.trim());
                        return !bookedTimes.contains(parsedSlot);
                    } catch (Exception e) {
                        return true;
                    }
                })
                .collect(Collectors.toList());
    }

    /**
     * Filter doctors by optional name, specialty, and available time slot.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> filterDoctorsByNameSpecilityandTime(String name, String specialty, String time) {
        List<Doctor> allDoctors = doctorRepository.findAll();

        List<Doctor> filtered = allDoctors.stream()
                .filter(doc -> Boolean.TRUE.equals(doc.getIsActive()))
                .filter(doc -> {
                    if (name == null || name.isBlank() || "all".equalsIgnoreCase(name) || "null".equalsIgnoreCase(name)) {
                        return true;
                    }
                    return doc.getName() != null && doc.getName().toLowerCase().contains(name.trim().toLowerCase());
                })
                .filter(doc -> {
                    if (specialty == null || specialty.isBlank() || "all".equalsIgnoreCase(specialty) || "null".equalsIgnoreCase(specialty)) {
                        return true;
                    }
                    return doc.getSpecialty() != null && doc.getSpecialty().equalsIgnoreCase(specialty.trim());
                })
                .filter(doc -> {
                    if (time == null || time.isBlank() || "all".equalsIgnoreCase(time) || "null".equalsIgnoreCase(time)) {
                        return true;
                    }
                    return doc.getAvailableTimes() != null
                            && doc.getAvailableTimes().stream().anyMatch(t -> t.equalsIgnoreCase(time.trim()));
                })
                .collect(Collectors.toList());

        Map<String, Object> result = new HashMap<>();
        result.put("doctors", filtered);
        result.put("count", filtered.size());
        return result;
    }
}
