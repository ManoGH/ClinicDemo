package com.smartclinic.service;

import com.smartclinic.repository.AdminRepository;
import com.smartclinic.repository.DoctorRepository;
import com.smartclinic.repository.PatientRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Service
public class TokenService {

    private final AdminRepository adminRepository;
    private final DoctorRepository doctorRepository;
    private final PatientRepository patientRepository;

    @Value("${jwt.secret:SmartClinicDefaultSecretKeyMustBeAtLeast32BytesLong!}")
    private String jwtSecret;

    @Value("${jwt.expiration.ms:86400000}")
    private long jwtExpirationMs;

    public TokenService(
            AdminRepository adminRepository,
            DoctorRepository doctorRepository,
            PatientRepository patientRepository) {
        this.adminRepository = adminRepository;
        this.doctorRepository = doctorRepository;
        this.patientRepository = patientRepository;
    }

    /**
     * Build the HMAC-SHA signing key from the configured secret.
     */
    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Generate a signed JWT token containing the user's email/identifier as subject and role claim.
     */
    public String generateToken(String identifier) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + jwtExpirationMs);

        return Jwts.builder()
                .subject(identifier)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(getSigningKey())
                .compact();
    }

    /**
     * Extract the subject (email/username) from a JWT token.
     */
    public String extractEmail(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return claims.getSubject();
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Validate a JWT token and verify that the subject exists for the expected user role.
     */
    public ResponseEntity<Map<String, String>> validateToken(String token, String userRole) {
        Map<String, String> response = new HashMap<>();

        if (token == null || token.isBlank() || userRole == null || userRole.isBlank()) {
            response.put("message", "Token and user role are required");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }

        String identifier = extractEmail(token);
        if (identifier == null) {
            response.put("message", "Invalid or expired token");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }

        boolean validUser = switch (userRole.toLowerCase()) {
            case "admin" -> adminRepository.findByUsername(identifier).isPresent();
            case "doctor" -> doctorRepository.findByEmail(identifier).isPresent();
            case "patient" -> patientRepository.findByEmail(identifier).isPresent();
            default -> false;
        };

        if (!validUser) {
            response.put("message", "Unauthorized access for role: " + userRole);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }

        response.put("message", "Token is valid");
        return ResponseEntity.ok(response);
    }
}
