# Database Schema Design — Smart Clinic Management System

This document outlines the relational **MySQL 8.0+** database design for the **Smart Clinic Management System**, including the Entity-Relationship overview, normalized table definitions (DDL), constraints, indexes, stored procedures for operational reporting, and integration boundaries with the NoSQL clinical store.

---

## 1. Architectural Overview & Polyglot Boundary

The system employs a polyglot persistence strategy:
* **MySQL (Relational Store):** Manages structured, transactional entities requiring ACID guarantees, referential integrity, and double-booking prevention (`admins`, `doctors`, `doctor_schedules`, `patients`, `appointments`).
* **MongoDB (NoSQL Store):** Stores flexible, schema-evolving clinical encounter notes, symptoms, and prescriptions, linked back to MySQL via `appointment_id`, `patient_id`, and `doctor_id`.

---

## 2. Entity-Relationship (ER) Diagram

```text
+-------------------+       +------------------------+
|      doctors      |1     *|    doctor_schedules    |
+-------------------+-------+------------------------+
| PK doctor_id      |       | PK schedule_id         |
|    full_name      |       | FK doctor_id           |
|    specialty      |       |    day_of_week         |
|    license_number |       |    start_time          |
|    email          |       |    end_time            |
|    phone          |       |    slot_duration_mins  |
|    slot_duration  |       +------------------------+
|    is_active      |
+-------------------+
          | 1
          |
          | *
+-------------------+       +------------------------+
|   appointments    |*     1|        patients        |
+-------------------+-------+------------------------+
| PK appointment_id |       | PK patient_id          |
|    booking_ref    |       |    full_name           |
| FK patient_id     |       |    date_of_birth       |
| FK doctor_id      |       |    gender              |
|    appointment_dt |       |    email               |
|    status         |       |    phone               |
|    reason         |       |    address             |
+-------------------+       +------------------------+

+-------------------+
|      admins       |
+-------------------+
| PK admin_id       |
|    full_name      |
|    email          |
|    role           |
+-------------------+
```

---

## 3. MySQL Table Definitions (DDL)

### 3.1 `admins` Table
Stores clinic administrative staff responsible for managing doctor schedules, patient check-ins, and reports.

```sql
CREATE TABLE admins (
    admin_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(100) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(50) NOT NULL DEFAULT 'CLINIC_ADMIN',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

### 3.2 `doctors` Table
Stores medical practitioner profiles, specialties, and active status.

```sql
CREATE TABLE doctors (
    doctor_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(100) NOT NULL,
    specialty VARCHAR(100) NOT NULL,
    license_number VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(150) NOT NULL UNIQUE,
    phone VARCHAR(20) NOT NULL,
    slot_duration_mins INT NOT NULL DEFAULT 30,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_doctors_specialty (specialty),
    INDEX idx_doctors_active (is_active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

### 3.3 `doctor_schedules` Table
Defines weekly recurring availability windows per doctor used to compute open booking slots.

```sql
CREATE TABLE doctor_schedules (
    schedule_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    doctor_id BIGINT NOT NULL,
    day_of_week ENUM('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY') NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_schedule_doctor FOREIGN KEY (doctor_id)
        REFERENCES doctors(doctor_id) ON DELETE CASCADE,
    CONSTRAINT chk_schedule_time CHECK (end_time > start_time),
    UNIQUE KEY uk_doctor_day_window (doctor_id, day_of_week, start_time, end_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

### 3.4 `patients` Table
Stores registered patient demographics and contact details.

```sql
CREATE TABLE patients (
    patient_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(100) NOT NULL,
    date_of_birth DATE NOT NULL,
    gender ENUM('MALE', 'FEMALE', 'OTHER') NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    phone VARCHAR(20) NOT NULL,
    address VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_patients_phone (phone),
    INDEX idx_patients_name (full_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

### 3.5 `appointments` Table
Core transactional table linking patients and doctors to specific date-time slots. Includes a composite index to optimize schedule lookups and prevent double-booking.

```sql
CREATE TABLE appointments (
    appointment_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_reference VARCHAR(36) NOT NULL UNIQUE,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    appointment_datetime DATETIME NOT NULL,
    status ENUM('SCHEDULED', 'CHECKED_IN', 'COMPLETED', 'CANCELLED', 'NO_SHOW') NOT NULL DEFAULT 'SCHEDULED',
    reason VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_appointment_patient FOREIGN KEY (patient_id)
        REFERENCES patients(patient_id) ON DELETE RESTRICT,
    CONSTRAINT fk_appointment_doctor FOREIGN KEY (doctor_id)
        REFERENCES doctors(doctor_id) ON DELETE RESTRICT,
    INDEX idx_appointments_doctor_dt (doctor_id, appointment_datetime),
    INDEX idx_appointments_patient_dt (patient_id, appointment_datetime),
    INDEX idx_appointments_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

---

## 4. Reporting Stored Procedures

To keep heavy operational aggregations close to the data layer (supporting **US-ADM-03**), the database exposes stored procedures called by the Spring Boot Reporting Service.

### 4.1 `sp_get_clinic_summary_report`
Generates overall appointment counts and per-doctor utilization metrics for a specified date range.

```sql
DELIMITER //

CREATE PROCEDURE sp_get_clinic_summary_report(
    IN p_start_date DATE,
    IN p_end_date DATE
)
BEGIN
    -- Result Set 1: Overall Clinic Summary
    SELECT
        COUNT(*) AS total_appointments,
        SUM(CASE WHEN status = 'COMPLETED' THEN 1 ELSE 0 END) AS completed_visits,
        SUM(CASE WHEN status = 'SCHEDULED' THEN 1 ELSE 0 END) AS upcoming_scheduled,
        SUM(CASE WHEN status = 'CHECKED_IN' THEN 1 ELSE 0 END) AS checked_in,
        SUM(CASE WHEN status = 'CANCELLED' THEN 1 ELSE 0 END) AS cancelled_visits,
        SUM(CASE WHEN status = 'NO_SHOW' THEN 1 ELSE 0 END) AS no_shows
    FROM appointments
    WHERE DATE(appointment_datetime) BETWEEN p_start_date AND p_end_date;

    -- Result Set 2: Per-Doctor Breakdown
    SELECT
        d.doctor_id,
        d.full_name AS doctor_name,
        d.specialty,
        COUNT(a.appointment_id) AS total_assigned,
        SUM(CASE WHEN a.status = 'COMPLETED' THEN 1 ELSE 0 END) AS completed_count,
        SUM(CASE WHEN a.status = 'CANCELLED' THEN 1 ELSE 0 END) AS cancelled_count,
        SUM(CASE WHEN a.status = 'NO_SHOW' THEN 1 ELSE 0 END) AS no_show_count
    FROM doctors d
    LEFT JOIN appointments a
        ON d.doctor_id = a.doctor_id
        AND DATE(a.appointment_datetime) BETWEEN p_start_date AND p_end_date
    WHERE d.is_active = TRUE
    GROUP BY d.doctor_id, d.full_name, d.specialty
    ORDER BY total_assigned DESC;
END //

DELIMITER ;
```

---

## 5. JPA Entity & Validation Alignment

Each MySQL table maps directly to a Spring Data JPA `@Entity` class with Jakarta Bean Validation annotations:
* **`doctors` / `patients`:** `@NotBlank` on names and license numbers, `@Email` on email fields, `@Past` on `date_of_birth`, and `@Min(10)` on `slot_duration_mins`.
* **`appointments`:** `@NotNull` on `patientId`, `doctorId`, and `appointmentDatetime`, `@Future` on new booking timestamps, and `@Enumerated(EnumType.STRING)` for `status` lifecycle transitions.
* **Concurrency & Double-Booking Control:** Service-layer transactional checks (`@Transactional`) query `idx_appointments_doctor_dt` for active statuses (`SCHEDULED`, `CHECKED_IN`, `COMPLETED`) before persisting a new booking.