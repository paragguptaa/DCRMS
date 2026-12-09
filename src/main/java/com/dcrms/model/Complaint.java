package com.dcrms.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "complaints")
public class Complaint {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true)
    private String ticketNumber;

    @NotBlank
    private String title;

    @NotBlank
    @Column(length = 2000)
    private String description;

    @Enumerated(EnumType.STRING)
    private User.Department category;

    @Enumerated(EnumType.STRING)
    private Status status = Status.SUBMITTED;

    @Enumerated(EnumType.STRING)
    private Priority priority = Priority.MEDIUM;

    private String location;
    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();
    private LocalDateTime resolvedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "complainant_id")
    private User complainant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_to_id")
    private User assignedTo;

    @OneToMany(mappedBy = "complaint", cascade = CascadeType.ALL, fetch = FetchType.LAZY, orphanRemoval = true)
    @OrderBy("createdAt ASC")
    private List<ComplaintUpdate> updates = new ArrayList<>();

    private Integer citizenRating;
    private String citizenFeedback;

    // ---- Geo-location (used for duplicate detection) ----
    private Double latitude;
    private Double longitude;

    // ---- Citizen-uploaded photo of the issue ----
    private String imagePath;

    // ---- AI category suggestion (advisory only, never overwrites `category`) ----
    private String predictedCategory;
    private Double predictionConfidence;

    // ---- Set if the citizen chose "Continue Anyway" past a duplicate warning ----
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "duplicate_of_id")
    private Complaint duplicateOf;

    // ---- Resolution proof (required before a complaint can move to RESOLVED) ----
    private String resolutionProofPath;
    @Column(length = 1000)
    private String resolutionDescription;

    public enum Status { SUBMITTED, UNDER_REVIEW, IN_PROGRESS, RESOLVED, CLOSED, REJECTED }
    public enum Priority { LOW, MEDIUM, HIGH, URGENT }

    @PreUpdate
    public void preUpdate() { this.updatedAt = LocalDateTime.now(); }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTicketNumber() { return ticketNumber; }
    public void setTicketNumber(String t) { this.ticketNumber = t; }
    public String getTitle() { return title; }
    public void setTitle(String t) { this.title = t; }
    public String getDescription() { return description; }
    public void setDescription(String d) { this.description = d; }
    public User.Department getCategory() { return category; }
    public void setCategory(User.Department c) { this.category = c; }
    public Status getStatus() { return status; }
    public void setStatus(Status s) { this.status = s; }
    public Priority getPriority() { return priority; }
    public void setPriority(Priority p) { this.priority = p; }
    public String getLocation() { return location; }
    public void setLocation(String l) { this.location = l; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime t) { this.createdAt = t; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime t) { this.updatedAt = t; }
    public LocalDateTime getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(LocalDateTime t) { this.resolvedAt = t; }
    public User getComplainant() { return complainant; }
    public void setComplainant(User u) { this.complainant = u; }
    public User getAssignedTo() { return assignedTo; }
    public void setAssignedTo(User u) { this.assignedTo = u; }
    public List<ComplaintUpdate> getUpdates() { return updates; }
    public Integer getCitizenRating() { return citizenRating; }
    public void setCitizenRating(Integer r) { this.citizenRating = r; }
    public String getCitizenFeedback() { return citizenFeedback; }
    public void setCitizenFeedback(String f) { this.citizenFeedback = f; }
    public Double getLatitude() { return latitude; }
    public void setLatitude(Double lat) { this.latitude = lat; }
    public Double getLongitude() { return longitude; }
    public void setLongitude(Double lon) { this.longitude = lon; }
    public String getImagePath() { return imagePath; }
    public void setImagePath(String p) { this.imagePath = p; }
    public String getPredictedCategory() { return predictedCategory; }
    public void setPredictedCategory(String c) { this.predictedCategory = c; }
    public Double getPredictionConfidence() { return predictionConfidence; }
    public void setPredictionConfidence(Double c) { this.predictionConfidence = c; }
    public Complaint getDuplicateOf() { return duplicateOf; }
    public void setDuplicateOf(Complaint c) { this.duplicateOf = c; }
    public String getResolutionProofPath() { return resolutionProofPath; }
    public void setResolutionProofPath(String p) { this.resolutionProofPath = p; }
    public String getResolutionDescription() { return resolutionDescription; }
    public void setResolutionDescription(String d) { this.resolutionDescription = d; }
}
