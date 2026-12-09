package com.dcrms.service;

import com.dcrms.model.Complaint;
import com.dcrms.model.User;
import com.dcrms.repository.ComplaintRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DuplicateComplaintServiceTest {

    private ComplaintRepository complaintRepository;
    private DuplicateComplaintService service;

    @BeforeEach
    void setUp() {
        complaintRepository = mock(ComplaintRepository.class);
        // radius=50m, similarity threshold=0.70, matching application.properties defaults
        service = new DuplicateComplaintService(complaintRepository, 50.0, 0.70);
    }

    @Test
    void haversine_knownDistance_isApproximatelyCorrect() {
        // Roughly 1 degree of latitude ~= 111.19 km at the equator
        double distance = service.haversineMeters(0.0, 0.0, 1.0, 0.0);
        assertEquals(111_190, distance, 1_000); // within 1km tolerance
    }

    @Test
    void haversine_samePoint_isZero() {
        assertEquals(0.0, service.haversineMeters(28.6, 77.2, 28.6, 77.2), 0.0001);
    }

    @Test
    void textSimilarity_identicalText_isOne() {
        String text = "Large pothole near the school causing accidents";
        assertEquals(1.0, service.textSimilarity(text, text), 0.0001);
    }

    @Test
    void textSimilarity_completelyDifferentText_isZero() {
        double sim = service.textSimilarity(
                "Water leakage near the main road",
                "Garbage pile up near the school park");
        assertTrue(sim < 0.3, "Expected low similarity, got " + sim);
    }

    @Test
    void textSimilarity_similarDescriptions_isHigh() {
        double sim = service.textSimilarity(
                "Large pothole on the main road causing accidents",
                "Big pothole on main road causing accidents daily");
        assertTrue(sim > 0.4, "Expected reasonably high similarity, got " + sim);
    }

    @Test
    void findLikelyDuplicate_returnsNull_whenCoordinatesMissing() {
        assertNull(service.findLikelyDuplicate(User.Department.ROADS, "pothole", null, null));
    }

    @Test
    void findLikelyDuplicate_findsMatch_withinRadiusSameCategoryAndSimilarText() {
        Complaint existing = new Complaint();
        existing.setDescription("Large pothole near the school causing accidents");
        existing.setCategory(User.Department.ROADS);
        existing.setStatus(Complaint.Status.SUBMITTED);
        existing.setLatitude(28.6000);
        existing.setLongitude(77.2000);
        existing.setCreatedAt(LocalDateTime.now());

        when(complaintRepository.findByCategoryOrderByCreatedAtDesc(User.Department.ROADS))
                .thenReturn(List.of(existing));

        // ~10 meters away, essentially the same location
        DuplicateComplaintService.Match match = service.findLikelyDuplicate(
                User.Department.ROADS,
                "Large pothole near the school causing accidents",
                28.60009, 77.2000);

        assertNotNull(match);
        assertSame(existing, match.complaint());
        assertTrue(match.distanceMeters() < 50);
    }

    @Test
    void findLikelyDuplicate_ignoresResolvedComplaints() {
        Complaint resolved = new Complaint();
        resolved.setDescription("Large pothole near the school causing accidents");
        resolved.setCategory(User.Department.ROADS);
        resolved.setStatus(Complaint.Status.RESOLVED); // not "active"
        resolved.setLatitude(28.6000);
        resolved.setLongitude(77.2000);
        resolved.setCreatedAt(LocalDateTime.now());

        when(complaintRepository.findByCategoryOrderByCreatedAtDesc(User.Department.ROADS))
                .thenReturn(List.of(resolved));

        DuplicateComplaintService.Match match = service.findLikelyDuplicate(
                User.Department.ROADS,
                "Large pothole near the school causing accidents",
                28.6000, 77.2000);

        assertNull(match);
    }
}
