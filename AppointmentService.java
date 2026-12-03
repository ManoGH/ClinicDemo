package com.smartclinic.service;

import com.smartclinic.model.Appointment;
import com.smartclinic.model.Appointment.AppointmentStatus;
import com.smartclinic.model.Doctor;
import com.smartclinic.model.Patient;
import com.smartclinic.repository.AppointmentRepository;
import com.smartclinic.repository.DoctorRepository;
import com.smartclinic.repository.PatientRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class AppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final TokenService tokenService;

    public AppointmentService(
            AppointmentRepository appointmentRepository,
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            TokenService tokenService) {
        this.appointmentRepository = appointmentRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.tokenService = tokenService;
    }

    /**
     * Book a new appointment after validating doctor, patient, and slot availability.
     */
    @Transactional
    public int bookAppointment(Appointment appointment) {
        try {
            if (appointment == null || appointment.getDoctor() == null || appointment.getPatient() == null) {
                return 0;
            }

            Long doctorId = appointment.getDoctor().getId();
            Long patientId = appointment.getPatient().getId();
            LocalDateTime appointmentTime = appointment.getAppointmentTime();

            Optional<Doctor> doctorOpt = doctorRepository.findById(doctorId);
            Optional<Patient> patientOpt = patientRepository.findById(patientId);

            if (doctorOpt.isEmpty() || patientOpt.isEmpty() || appointmentTime == null) {
                return 0;
            }

            // Prevent double-booking the same doctor at the same time
            boolean alreadyBooked = appointmentRepository
                    .existsByDoctorIdAndAppointmentTimeAndStatusNot(
                            doctorId, appointmentTime, AppointmentStatus.CANCELLED);

            if (alreadyBooked) {
                return -1;
            }

            appointment.setDoctor(doctorOpt.get());
            appointment.setPatient(patientOpt.get());
            if (appointment.getStatus() == null) {
                appointment.setStatus(AppointmentStatus.SCHEDULED);
            }

            appointmentRepository.save(appointment);
            return 1;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Update an existing appointment (e.g., reschedule time or update status/reason).
     */
    @Transactional
    public ResponseEntity<Map<String, String>> updateAppointment(Appointment appointment) {
        Map<String, String> response = new HashMap<>();

        if (appointment == null || appointment.getId() == null) {
            response.put("message", "Appointment ID is required");
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }

        Optional<Appointment> existingOpt = appointmentRepository.findById(appointment.getId());
        if (existingOpt.isEmpty()) {
            response.put("message", "Appointment not found");
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
        }

        Appointment existing = existingOpt.get();

        // Check if rescheduling to a new time that conflicts with another booking
        if (appointment.getAppointmentTime() != null
                && !appointment.getAppointmentTime().equals(existing.getAppointmentTime())) {
            Long doctorId = (appointment.getDoctor() != null && appointment.getDoctor().getId() != null)
                    ? appointment.getDoctor().getId()
                    : existing.getDoctor().getId();

            boolean conflict = appointmentRepository
                    .existsByDoctorIdAndAppointmentTimeAndStatusNot(
                            doctorId, appointment.getAppointmentTime(), AppointmentStatus.CANCELLED);

            if (conflict) {
                response.put("message", "Selected time slot is already booked for this doctor");
                return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
            }
            existing.setAppointmentTime(appointment.getAppointmentTime());
        }

        if (appointment.getStatus() != null) {
            existing.setStatus(appointment.getStatus());
        }

        if (appointment.getReasonForVisit() != null) {
            existing.setReasonForVisit(appointment.getReasonForVisit());
        }

        appointmentRepository.save(existing);
        response.put("message", "Appointment updated successfully");
        return ResponseEntity.ok(response);
    }

    /**
     * Cancel an existing appointment owned by the requesting patient.
     */
    @Transactional
    public ResponseEntity<Map<String, String>> cancelAppointment(long id, String token) {
        Map<String, String> response = new HashMap<>();

        Optional<Appointment> appointmentOpt = appointmentRepository.findById(id);
        if (appointmentOpt.isEmpty()) {
            response.put("message", "Appointment not found");
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
        }

        Appointment appointment = appointmentOpt.get();
        String tokenEmail = tokenService.extractEmail(token);

        if (tokenEmail == null || !tokenEmail.equalsIgnoreCase(appointment.getPatient().getEmail())) {
            response.put("message", "Unauthorized to cancel this appointment");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }

        appointment.setStatus(AppointmentStatus.CANCELLED);
        appointmentRepository.save(appointment);

        response.put("message", "Appointment cancelled successfully");
        return ResponseEntity.ok(response);
    }

    /**
     * Retrieve appointments for a doctor on a given date, optionally filtered by patient name.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getAppointment(String pname, LocalDate date, String token) {
        Map<String, Object> result = new HashMap<>();

        String doctorEmail = tokenService.extractEmail(token);
        Optional<Doctor> doctorOpt = doctorRepository.findByEmail(doctorEmail);

        if (doctorOpt.isEmpty()) {
            result.put("message", "Doctor not found for token");
            result.put("appointments", List.of());
            return result;
        }

        Doctor doctor = doctorOpt.get();
        LocalDateTime startOfDay = date.atStartOfDay();
        LocalDateTime endOfDay = date.atTime(LocalTime.MAX);

        List<Appointment> appointments;
        if (pname != null && !pname.isBlank() && !"null".equalsIgnoreCase(pname)) {
            appointments = appointmentRepository
                    .findByDoctorIdAndPatientNameContainingIgnoreCaseAndAppointmentTimeBetween(
                            doctor.getId(), pname.trim(), startOfDay, endOfDay);
        } else {
            appointments = appointmentRepository
                    .findByDoctorIdAndAppointmentTimeBetween(doctor.getId(), startOfDay, endOfDay);
        }

        result.put("doctorId", doctor.getId());
        result.put("date", date);
        result.put("appointments", appointments);
        return result;
    }

    /**
     * Update appointment status directly (e.g., SCHEDULED -> COMPLETED or NO_SHOW).
     */
    @Transactional
    public ResponseEntity<Map<String, String>> changeStatus(Long appointmentId, AppointmentStatus status) {
        Map<String, String> response = new HashMap<>();

        Optional<Appointment> appointmentOpt = appointmentRepository.findById(appointmentId);
        if (appointmentOpt.isEmpty()) {
            response.put("message", "Appointment not found");
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
        }

        Appointment appointment = appointmentOpt.get();
        appointment.setStatus(status);
        appointmentRepository.save(appointment);

        response.put("message", "Appointment status updated to " + status);
        return ResponseEntity.ok(response);
    }
}
