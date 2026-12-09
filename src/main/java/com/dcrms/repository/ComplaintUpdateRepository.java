package com.dcrms.repository;

import com.dcrms.model.Complaint;
import com.dcrms.model.ComplaintUpdate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ComplaintUpdateRepository extends JpaRepository<ComplaintUpdate, Long> {
    List<ComplaintUpdate> findByComplaintOrderByCreatedAtAsc(Complaint complaint);
}
