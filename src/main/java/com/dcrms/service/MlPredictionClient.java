package com.dcrms.service;

import com.dcrms.exception.MlServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Calls the Python ML service (see /ml-service) to suggest a complaint category from
 * a photo. This is ALWAYS advisory: the citizen/staff still picks the final category.
 *
 * dcrms.ml.demo-mode=false (default): calls the Python service for a real prediction.
 * If the service is unreachable, only a clearly-labelled filename-hint demo guess is
 * offered; otherwise the call fails with MlServiceException and the UI tells the
 * citizen to pick a category manually. Random guesses are used only when
 * dcrms.ml.demo-mode=true, and are always flagged demo=true.
 */
@Service
public class MlPredictionClient {

    private static final Logger log = LoggerFactory.getLogger(MlPredictionClient.class);
    private static final List<String> DEMO_CATEGORIES = List.of(
            "Sanitation", "Road Damage", "Water", "Electricity",
            "Street Light", "Drainage", "Public Area", "Other"
    );

    private final RestClient restClient;
    private final boolean demoMode;
    private final Random random = new Random();

    public MlPredictionClient(@Value("${dcrms.ml.service-url}") String serviceUrl,
                               @Value("${dcrms.ml.demo-mode}") boolean demoMode) {
        this.restClient = RestClient.builder().baseUrl(serviceUrl).build();
        this.demoMode = demoMode;
    }

    public record Prediction(String category, double confidence, boolean demo,
                              String method, boolean lowConfidence) {}

    public Prediction predictCategory(MultipartFile image) {
        if (demoMode) {
            return demoPrediction(image);
        }
        try {
            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            ByteArrayResource resource = new ByteArrayResource(image.getBytes()) {
                @Override
                public String getFilename() {
                    return "upload." + extensionOf(image.getOriginalFilename());
                }
            };
            body.add("image", resource);

            Map<?, ?> response = restClient.post()
                    .uri("/predict-category")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(Map.class);

            if (response == null || !response.containsKey("category")) {
                log.warn("ML service returned an unexpected response");
                return fallback(image);
            }
            double confidence = response.get("confidence") instanceof Number n ? n.doubleValue() : 0.0;
            boolean demo = Boolean.TRUE.equals(response.get("demo"));
            String method = response.get("method") != null ? String.valueOf(response.get("method")) : "image model";
            boolean low = Boolean.TRUE.equals(response.get("lowConfidence"));
            return new Prediction(String.valueOf(response.get("category")), confidence, demo, method, low);
        } catch (IOException | RuntimeException e) {
            log.warn("ML service call failed ({})", e.getMessage());
            return fallback(image);
        }
    }

    /**
     * Used only when the Python service can't be reached. We do NOT invent a random
     * category here: if the filename gives a clear hint we offer it as a labelled demo
     * guess, otherwise we report the AI as unavailable and the citizen picks manually.
     */
    private Prediction fallback(MultipartFile image) {
        Prediction hint = filenameHint(image);
        if (hint != null) return hint;
        throw new MlServiceException("ML service unavailable and no filename hint available");
    }

    private Prediction demoPrediction(MultipartFile image) {
        Prediction hint = filenameHint(image);
        if (hint != null) return hint;
        String category = DEMO_CATEGORIES.get(random.nextInt(DEMO_CATEGORIES.size()));
        double confidence = 0.55 + random.nextDouble() * 0.25;
        return new Prediction(category, Math.round(confidence * 100.0) / 100.0, true, "demo", true);
    }

    /** Category guess from words in the filename (e.g. "pothole.jpg"), or null if none match. */
    private Prediction filenameHint(MultipartFile image) {
        String name = image.getOriginalFilename() == null ? "" : image.getOriginalFilename().toLowerCase();
        String category = null;
        if (name.contains("garbage") || name.contains("waste") || name.contains("trash")) category = "Sanitation";
        else if (name.contains("road") || name.contains("pothole")) category = "Road Damage";
        else if (name.contains("water") || name.contains("leak")) category = "Water";
        else if (name.contains("light") || name.contains("lamp")) category = "Street Light";
        else if (name.contains("wire") || name.contains("electric")) category = "Electricity";
        else if (name.contains("drain") || name.contains("sewer")) category = "Drainage";
        if (category == null) return null;
        return new Prediction(category, 0.60, true, "demo (filename hint)", true);
    }

    private String extensionOf(String filename) {
        if (filename == null || !filename.contains(".")) return "jpg";
        return filename.substring(filename.lastIndexOf('.') + 1);
    }
}
