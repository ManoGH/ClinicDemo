User Stories — Smart Clinic Management System

This document defines the functional requirements and acceptance criteria for the core user roles (Admin, Doctor, and Patient) in the Smart Clinic Management System.

1. Admin User Stories

US-ADM-01: Manage Doctor Profiles and Availability

Role: Clinic Administrator

User Story: As an Admin, I want to add, update, and deactivate doctor profiles and configure their weekly consultation schedules so that patients only see accurate availability when booking appointments.

Priority: High

Story Points: 5

Acceptance Criteria:

[ ] Admin can create a doctor record with full name, medical specialty, license/registration number, email, phone number, and consultation slot duration.

[ ] Admin can update doctor schedules or mark a doctor as inactive.

[ ] Deactivating a doctor prevents new appointment bookings for that doctor.

[ ] Server-side Bean Validation rejects missing required fields, malformed emails, or overlapping availability slots with HTTP 400 Bad Request.

US-ADM-02: Manage Patient Records and Check-In Status

Role: Clinic Administrator

User Story: As an Admin, I want to search patient records and update appointment check-in statuses at the front desk so that doctors know when patients have arrived.

Priority: Medium

Story Points: 3

Acceptance Criteria:

[ ] Admin can search patients by name, ID, or phone number.

[ ] Admin can update an appointment status from SCHEDULED to CHECKED_IN or NO_SHOW.

[ ] Status transitions follow valid lifecycle rules (e.g., a CANCELLED appointment cannot be marked CHECKED_IN).

US-ADM-03: Generate Clinic Utilization and Summary Reports

Role: Clinic Administrator

User Story: As an Admin, I want to generate daily and monthly clinic summary reports so that I can track appointment volume, cancellation rates, and per-doctor workload.

Priority: High

Story Points: 5

Acceptance Criteria:

[ ] Reporting endpoint invokes the underlying relational database stored procedure with date range parameters.

[ ] Report returns total appointments, completed visits, cancellations, no-shows, and breakdown by doctor/specialty.

[ ] Frontend renders the aggregated report cleanly in tabular/summary form.

2. Doctor User Stories

US-DOC-01: View Daily Appointment Schedule

Role: Doctor

User Story: As a Doctor, I want to view my chronological appointment schedule for any selected date along with patient summary details so that I can prepare for consultations efficiently.

Priority: High

Story Points: 3

Acceptance Criteria:

[ ] Doctor can filter their schedule by date (defaulting to the current date).

[ ] Each appointment card displays time slot, patient name, age/gender, reason for visit, and current status (SCHEDULED, CHECKED_IN, COMPLETED).

[ ] Only appointments assigned to the authenticated/selected doctor are displayed.

US-DOC-02: Record Consultation Notes and Prescriptions

Role: Doctor

User Story: As a Doctor, I want to document consultation notes, diagnoses, and prescribed medications after examining a patient so that a complete clinical history is maintained.

Priority: High

Story Points: 5

Acceptance Criteria:

[ ] Doctor can submit structured and unstructured clinical fields (symptoms, diagnosis, observations, prescriptions, follow-up instructions).

[ ] Clinical encounter record is persisted in the NoSQL database linked to patientId, doctorId, and appointmentId.

[ ] Submitting consultation notes automatically transitions the associated appointment status to COMPLETED.

US-DOC-03: Review Patient Past Consultation History

Role: Doctor

User Story: As a Doctor, I want to view a patient's previous consultation notes and prescriptions during a visit so that I can make informed clinical decisions.

Priority: Medium

Story Points: 3

Acceptance Criteria:

[ ] Doctor can retrieve chronological past encounter records for a given patientId.

[ ] History view displays visit date, attending doctor, diagnosis, and prescribed medications.

3. Patient User Stories

US-PAT-01: Register and Manage Personal Profile

Role: Patient

User Story: As a Patient, I want to register an account and update my contact and demographic details so that the clinic has accurate information for my visits.

Priority: High

Story Points: 3

Acceptance Criteria:

[ ] Patient can register with full name, date of birth, gender, email, phone number, and address.

[ ] Duplicate email registrations are rejected with an appropriate conflict error (409 Conflict).

[ ] JPA validation enforces valid email formatting, non-empty names, and past date of birth.

US-PAT-02: Search Doctors and Book an Appointment

Role: Patient

User Story: As a Patient, I want to browse doctors by specialty and book an available time slot so that I can schedule a clinic consultation online.

Priority: High

Story Points: 5

Acceptance Criteria:

[ ] Patient can filter active doctors by specialty or name and view open time slots for a chosen date.

[ ] Booking a slot creates an appointment with status SCHEDULED and returns a unique booking reference ID.

[ ] Concurrent or duplicate bookings for the same doctor and time slot are blocked to prevent double-booking.

[ ] Booking a slot in the past is rejected by server-side validation.

US-PAT-03: View, Reschedule, or Cancel Appointments

Role: Patient

User Story: As a Patient, I want to view my upcoming and past appointments and cancel or reschedule upcoming bookings so that I can manage changes to my availability.

Priority: Medium

Story Points: 3

Acceptance Criteria:

[ ] Patient dashboard separates upcoming appointments from past appointment history.

[ ] Canceling a SCHEDULED appointment updates its status to CANCELLED and releases the time slot for other patients.

[ ] Completed or past appointments cannot be canceled.

US-PAT-04: View Post-Visit Prescriptions and Summaries

Role: Patient

User Story: As a Patient, I want to access my consultation summaries and prescriptions after a completed visit so that I can follow my treatment plan accurately.

Priority: Low

Story Points: 3

Acceptance Criteria:

[ ] For any COMPLETED appointment, the patient can view the associated diagnosis, prescriptions, and follow-up notes.
