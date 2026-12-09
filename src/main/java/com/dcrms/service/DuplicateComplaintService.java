package com.dcrms.service;

import com.dcrms.model.Complaint;
import com.dcrms.model.User;
import com.dcrms.repository.ComplaintRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Detects whether a new complaint is likely a duplicate of an already-active complaint,
 * using: geographic proximity (Haversine) + same category + description text similarity
 * (Jaccard over word sets - lightweight, no external NLP dependency) + active status.
 * A "match" is advisory: the citizen decides whether to view the existing complaint or
 * continue filing a new one. Nothing is ever auto-rejected or deleted.
 */
@Service
public class DuplicateComplaintService {

    private static final double EARTH_RADIUS_METERS = 6_371_000;
    private static final Set<Complaint.Status> ACTIVE_STATUSES = Set.of(
            Complaint.Status.SUBMITTED, Complaint.Status.UNDER_REVIEW, Complaint.Status.IN_PROGRESS
    );

    private final ComplaintRepository complaintRepository;
    private final double radiusMeters;
    private final double textSimilarityThreshold;

    public DuplicateComplaintService(
            ComplaintRepository complaintRepository,
            @Value("${dcrms.duplicate.radius-meters}") double radiusMeters,
            @Value("${dcrms.duplicate.text-similarity-threshold}") double textSimilarityThreshold) {
        this.complaintRepository = complaintRepository;
        this.radiusMeters = radiusMeters;
        this.textSimilarityThreshold = textSimilarityThreshold;
    }

    public record Match(Complaint complaint, double distanceMeters, double textSimilarity) {}

    /** Returns the closest active-complaint match within radius/category/similarity thresholds, if any. */
    public Match findLikelyDuplicate(User.Department category, String description,
                                      Double latitude, Double longitude) {
        if (latitude == null || longitude == null || category == null) {
            return null; // can't compute distance without coordinates
        }
        List<Complaint> candidates = complaintRepository.findByCategoryOrderByCreatedAtDesc(category);

        Match best = null;
        for (Complaint candidate : candidates) {
            if (!ACTIVE_STATUSES.contains(candidate.getStatus())) continue;
            if (candidate.getLatitude() == null || candidate.getLongitude() == null) continue;

            double distance = haversineMeters(latitude, longitude, candidate.getLatitude(), candidate.getLongitude());
            if (distance > radiusMeters) continue;

            double similarity = textSimilarity(description, candidate.getDescription());
            if (similarity < textSimilarityThreshold) continue;

            if (best == null || distance < best.distanceMeters()) {
                best = new Match(candidate, distance, similarity);
            }
        }
        return best;
    }

    /** Haversine great-circle distance between two lat/lon points, in meters. */
    public double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }

    /** Jaccard similarity over lower-cased word sets - simple, dependency-free, good enough at this scale. */
    public double textSimilarity(String a, String b) {
        if (a == null || b == null || a.isBlank() || b.isBlank()) return 0.0;
        Set<String> wordsA = tokenize(a);
        Set<String> wordsB = tokenize(b);
        if (wordsA.isEmpty() || wordsB.isEmpty()) return 0.0;

        Set<String> intersection = new HashSet<>(wordsA);
        intersection.retainAll(wordsB);
        Set<String> union = new HashSet<>(wordsA);
        union.addAll(wordsB);

        return union.isEmpty() ? 0.0 : (double) intersection.size() / union.size();
    }

    private Set<String> tokenize(String text) {
        return Arrays.stream(text.toLowerCase().split("[^a-z0-9]+"))
                .filter(w -> w.length() > 2) // drop very short/stop-ish tokens
                .collect(Collectors.toSet());
    }
}
