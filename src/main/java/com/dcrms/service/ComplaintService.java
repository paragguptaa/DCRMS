package com.dcrms.service;

import com.dcrms.exception.ComplaintNotFoundException;
import com.dcrms.exception.ResolutionProofRequiredException;
import com.dcrms.model.*;
import com.dcrms.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
@Transactional
public class ComplaintService {

    private static final Logger log = LoggerFactory.getLogger(ComplaintService.class);

    private final ComplaintRepository complaintRepository;
    private final ComplaintUpdateRepository updateRepository;

    public ComplaintService(ComplaintRepository complaintRepository,
                             ComplaintUpdateRepository updateRepository) {
        this.complaintRepository = complaintRepository;
        this.updateRepository = updateRepository;
    }

    public Complaint submitComplaint(String title, String description, User.Department category,
                                      String location, Complaint.Priority priority, User complainant) {
        return submitComplaint(title, description, category, location, priority, complainant,
                null, null, null, null, null, null);
    }

    /**
     * Extended submit used by the citizen complaint form: adds geo-coordinates, an optional
     * uploaded photo, the AI category suggestion (advisory only), and a link to an existing
     * complaint if the citizen chose "Continue Anyway" past a duplicate warning.
     */
    public Complaint submitComplaint(String title, String description, User.Department category,
                                      String location, Complaint.Priority priority, User complainant,
                                      Double latitude, Double longitude, String imagePath,
                                      String predictedCategory, Double predictionConfidence,
                                      Complaint duplicateOf) {
        Complaint complaint = new Complaint();
        complaint.setTitle(title);
        complaint.setDescription(description);
        complaint.setCategory(category);
        complaint.setLocation(location);
        complaint.setPriority(priority);
        complaint.setComplainant(complainant);
        complaint.setTicketNumber(generateTicketNumber());
        complaint.setStatus(Complaint.Status.SUBMITTED);
        complaint.setLatitude(latitude);
        complaint.setLongitude(longitude);
        complaint.setImagePath(imagePath);
        complaint.setPredictedCategory(predictedCategory);
        complaint.setPredictionConfidence(predictionConfidence);
        complaint.setDuplicateOf(duplicateOf);

        Complaint saved = complaintRepository.save(complaint);
        addUpdate(saved, complainant, "Complaint submitted successfully.", Complaint.Status.SUBMITTED);
        return saved;
    }

    public Complaint assignComplaint(Long complaintId, User staff, User admin) {
        Complaint complaint = getById(complaintId);
        complaint.setAssignedTo(staff);
        complaint.setStatus(Complaint.Status.UNDER_REVIEW);
        addUpdate(complaint, admin,
                "Complaint assigned to " + staff.getFullName() + " (" + staff.getDepartment() + ")",
                Complaint.Status.UNDER_REVIEW);
        return complaintRepository.save(complaint);
    }

    public Complaint updateStatus(Long complaintId, Complaint.Status newStatus,
                                   String message, User updatedBy) {
        return updateStatus(complaintId, newStatus, message, updatedBy, null, null);
    }

    /**
     * Extended status update used by staff/admin: optionally attaches resolution proof +
     * description. A complaint can only move to RESOLVED once resolution proof exists on
     * it (either already stored from a previous call, or provided in this one) - this is
     * enforced here, in the service, so it can't be bypassed by any controller/endpoint.
     */
    public Complaint updateStatus(Long complaintId, Complaint.Status newStatus,
                                   String message, User updatedBy,
                                   String resolutionProofPath, String resolutionDescription) {
        Complaint complaint = getById(complaintId);

        if (resolutionProofPath != null) {
            complaint.setResolutionProofPath(resolutionProofPath);
        }
        if (resolutionDescription != null) {
            complaint.setResolutionDescription(resolutionDescription);
        }

        if (newStatus == Complaint.Status.RESOLVED && complaint.getResolutionProofPath() == null) {
            throw new ResolutionProofRequiredException(
                    "Please upload a resolution proof image before marking this complaint as resolved.");
        }

        complaint.setStatus(newStatus);
        if (newStatus == Complaint.Status.RESOLVED) {
            complaint.setResolvedAt(LocalDateTime.now());
        }
        addUpdate(complaint, updatedBy, message, newStatus);
        log.info("Complaint {} -> {} by {}", complaint.getTicketNumber(), newStatus, updatedBy.getUsername());
        return complaintRepository.save(complaint);
    }

    public Complaint submitFeedback(Long complaintId, int rating, String feedback, User citizen) {
        Complaint complaint = getById(complaintId);
        complaint.setCitizenRating(rating);
        complaint.setCitizenFeedback(feedback);
        complaint.setStatus(Complaint.Status.CLOSED);
        addUpdate(complaint, citizen, "Citizen rated: " + rating + "/5. " + feedback, Complaint.Status.CLOSED);
        return complaintRepository.save(complaint);
    }

    private void addUpdate(Complaint complaint, User user, String message, Complaint.Status status) {
        ComplaintUpdate update = new ComplaintUpdate();
        update.setComplaint(complaint);
        update.setUpdatedBy(user);
        update.setMessage(message);
        update.setStatusChanged(status);
        updateRepository.save(update);
    }

    public Complaint getById(Long id) {
        return complaintRepository.findById(id)
                .orElseThrow(() -> new ComplaintNotFoundException("Complaint not found: " + id));
    }

    public Optional<Complaint> findByTicket(String ticketNumber) {
        return complaintRepository.findByTicketNumber(ticketNumber);
    }

    public List<Complaint> getComplaintsByUser(User user) {
        return complaintRepository.findByComplainantOrderByCreatedAtDesc(user);
    }

    public List<Complaint> getComplaintsAssignedTo(User staff) {
        return complaintRepository.findByAssignedToOrderByCreatedAtDesc(staff);
    }

    public List<Complaint> getAllComplaints() {
        return complaintRepository.findAllByOrderByCreatedAtDesc();
    }

    public List<Complaint> getUnassignedComplaints() {
        return complaintRepository.findUnassignedComplaints();
    }

    public List<ComplaintUpdate> getTimeline(Complaint complaint) {
        return updateRepository.findByComplaintOrderByCreatedAtAsc(complaint);
    }

    public Map<String, Long> getStatusStats() {
        Map<String, Long> stats = new LinkedHashMap<>();
        for (Complaint.Status s : Complaint.Status.values()) {
            stats.put(s.name(), complaintRepository.countByStatus(s));
        }
        return stats;
    }

    public Map<String, Long> getCategoryStats() {
        Map<String, Long> stats = new LinkedHashMap<>();
        for (User.Department d : User.Department.values()) {
            stats.put(d.name(), complaintRepository.countByCategory(d));
        }
        return stats;
    }

    private String generateTicketNumber() {
        return "DCRMS-" + System.currentTimeMillis() % 1000000;
    }
}
