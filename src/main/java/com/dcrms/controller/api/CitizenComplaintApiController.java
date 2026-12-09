package com.dcrms.controller.api;

import com.dcrms.model.User;
import com.dcrms.service.DuplicateComplaintService;
import com.dcrms.service.MlPredictionClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * JSON endpoints backing the citizen "new complaint" form:
 *  - AI category suggestion from an uploaded photo (Feature 1)
 *  - Nearby-duplicate check before final submit (Feature 2)
 * Both live under /citizen/** so the existing SecurityConfig role matcher
 * (hasAnyRole("CITIZEN","ADMIN")) already protects them with no security changes needed.
 */
@RestController
@RequestMapping("/citizen/complaint")
public class CitizenComplaintApiController {

    private static final Logger log = LoggerFactory.getLogger(CitizenComplaintApiController.class);

    private final MlPredictionClient mlPredictionClient;
    private final DuplicateComplaintService duplicateComplaintService;

    public CitizenComplaintApiController(MlPredictionClient mlPredictionClient,
                                          DuplicateComplaintService duplicateComplaintService) {
        this.mlPredictionClient = mlPredictionClient;
        this.duplicateComplaintService = duplicateComplaintService;
    }

    @PostMapping("/predict-category")
    public Map<String, Object> predictCategory(@RequestParam("image") MultipartFile image) {
        MlPredictionClient.Prediction prediction = mlPredictionClient.predictCategory(image);
        log.info("AI category prediction: {} (confidence={}, demo={})",
                prediction.category(), prediction.confidence(), prediction.demo());

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("category", prediction.category());
        response.put("confidence", prediction.confidence());
        response.put("demo", prediction.demo());
        response.put("method", prediction.method());
        response.put("lowConfidence", prediction.lowConfidence());
        return response;
    }

    public record DuplicateCheckRequest(String category, String description, Double latitude, Double longitude) {}

    @PostMapping("/check-duplicate")
    public Map<String, Object> checkDuplicate(@RequestBody DuplicateCheckRequest request) {
        Map<String, Object> response = new LinkedHashMap<>();

        User.Department category;
        try {
            category = request.category() == null ? null : User.Department.valueOf(request.category());
        } catch (IllegalArgumentException e) {
            response.put("duplicateFound", false);
            return response;
        }

        DuplicateComplaintService.Match match = duplicateComplaintService.findLikelyDuplicate(
                category, request.description(), request.latitude(), request.longitude());

        if (match == null) {
            response.put("duplicateFound", false);
            return response;
        }

        log.info("Possible duplicate found: existing ticket {} at {}m, similarity={}",
                match.complaint().getTicketNumber(), Math.round(match.distanceMeters()), match.textSimilarity());

        response.put("duplicateFound", true);
        response.put("complaintId", match.complaint().getId());
        response.put("ticketNumber", match.complaint().getTicketNumber());
        response.put("title", match.complaint().getTitle());
        response.put("status", match.complaint().getStatus().name());
        response.put("distanceMeters", Math.round(match.distanceMeters()));
        response.put("createdAt", match.complaint().getCreatedAt().toString());
        return response;
    }
}
