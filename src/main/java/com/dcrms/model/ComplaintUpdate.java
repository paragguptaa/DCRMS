package com.dcrms.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "complaint_updates")
public class ComplaintUpdate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "complaint_id")
    private Complaint complaint;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_id")
    private User updatedBy;

    @Column(length = 1000)
    private String message;

    @Enumerated(EnumType.STRING)
    private Complaint.Status statusChanged;

    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Complaint getComplaint() { return complaint; }
    public void setComplaint(Complaint c) { this.complaint = c; }
    public User getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(User u) { this.updatedBy = u; }
    public String getMessage() { return message; }
    public void setMessage(String m) { this.message = m; }
    public Complaint.Status getStatusChanged() { return statusChanged; }
    public void setStatusChanged(Complaint.Status s) { this.statusChanged = s; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime t) { this.createdAt = t; }
}
