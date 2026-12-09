package com.dcrms.repository;

import com.dcrms.model.Complaint;
import com.dcrms.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ComplaintRepository extends JpaRepository<Complaint, Long> {
    List<Complaint> findByComplainantOrderByCreatedAtDesc(User complainant);
    List<Complaint> findByAssignedToOrderByCreatedAtDesc(User staff);
    List<Complaint> findByCategoryOrderByCreatedAtDesc(User.Department category);
    List<Complaint> findByStatusOrderByCreatedAtDesc(Complaint.Status status);
    Optional<Complaint> findByTicketNumber(String ticketNumber);

    @Query("SELECT COUNT(c) FROM Complaint c WHERE c.status = :status")
    long countByStatus(Complaint.Status status);

    @Query("SELECT COUNT(c) FROM Complaint c WHERE c.category = :category")
    long countByCategory(User.Department category);

    @Query("SELECT c FROM Complaint c WHERE c.assignedTo IS NULL AND c.status = 'SUBMITTED' ORDER BY c.createdAt ASC")
    List<Complaint> findUnassignedComplaints();

    List<Complaint> findAllByOrderByCreatedAtDesc();

    long countByDuplicateOfIsNotNull();
}
