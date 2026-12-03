package com.smartclinic.controller;

import com.smartclinic.model.Prescription;
import com.smartclinic.service.AppointmentService;
import com.smartclinic.service.PrescriptionService;
import com.smartclinic.service.TokenService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("${api.path:/api}/prescription")
public class PrescriptionController {

    private final PrescriptionService prescriptionService;
    private final TokenService tokenService;
    private final AppointmentService appointmentService;

    public PrescriptionController(
            PrescriptionService prescriptionService,
            TokenService tokenService,
            AppointmentService appointmentService) {
        this.prescriptionService = prescriptionService;
        this.tokenService = tokenService;
        this.appointmentService = appointmentService;
    }

    /**
     * Save a new prescription (Doctor token required).
     */
    @PostMapping("/{token}")
    public ResponseEntity<Map<String, String>> savePrescription(
            @Valid @RequestBody Prescription prescription,
            @PathVariable String token) {

        ResponseEntity<Map<String, String>> tokenValidation = tokenService.validateToken(token, "doctor");
        if (!tokenValidation.getStatusCode().is2xxSuccessful()) {
            return tokenValidation;
        }

        return prescriptionService.savePrescription(prescription);
    }

    /**
     * Retrieve prescription(s) by appointment ID (Doctor token required).
     */
    @GetMapping("/{appointmentId}/{token}")
    public ResponseEntity<Map<String, Object>> getPrescription(
            @PathVariable Long appointmentId,
            @PathVariable String token) {

        ResponseEntity<Map<String, String>> tokenValidation = tokenService.validateToken(token, "doctor");
        if (!tokenValidation.getStatusCode().is2xxSuccessful()) {
            Map<String, Object> errorResponse = new HashMap<>(tokenValidation.getBody());
            return ResponseEntity.status(tokenValidation.getStatusCode()).body(errorResponse);
        }

        return prescriptionService.getPrescription(appointmentId);
    }
}
