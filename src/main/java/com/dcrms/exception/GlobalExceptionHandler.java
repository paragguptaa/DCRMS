package com.dcrms.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Centralised error handling.
 * - For JSON/AJAX requests (path starts with /api-style JSON endpoints, or an
 *   explicit "application/json" Accept header) we return a small JSON error body.
 * - For normal form-post MVC flows we redirect back with a flash "error" message,
 *   matching the pattern the controllers already use.
 * Never leaks stack traces to the client.
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private boolean wantsJson(HttpServletRequest req) {
        String accept = req.getHeader("Accept");
        String uri = req.getRequestURI();
        return (accept != null && accept.contains("application/json"))
                || uri.contains("/predict-category")
                || uri.contains("/check-duplicate")
                || uri.contains("/analytics");
    }

    private ResponseEntity<Map<String, Object>> jsonError(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", message);
        return ResponseEntity.status(status).body(body);
    }

    @ExceptionHandler(InvalidFileException.class)
    public Object handleInvalidFile(InvalidFileException ex, HttpServletRequest req,
                                     RedirectAttributes redirectAttrs) {
        log.warn("Invalid file upload: {}", ex.getMessage());
        if (wantsJson(req)) return jsonError(HttpStatus.BAD_REQUEST, ex.getMessage());
        redirectAttrs.addFlashAttribute("error", ex.getMessage());
        return "redirect:" + req.getHeader("Referer");
    }

    @ExceptionHandler(MlServiceException.class)
    public Object handleMlService(MlServiceException ex, HttpServletRequest req) {
        log.warn("ML service issue: {}", ex.getMessage());
        return jsonError(HttpStatus.SERVICE_UNAVAILABLE,
                "AI prediction is temporarily unavailable. You can still choose a category manually.");
    }

    @ExceptionHandler(ResolutionProofRequiredException.class)
    public Object handleProofRequired(ResolutionProofRequiredException ex, HttpServletRequest req,
                                       RedirectAttributes redirectAttrs) {
        log.info("Blocked RESOLVED without proof: {}", ex.getMessage());
        if (wantsJson(req)) return jsonError(HttpStatus.BAD_REQUEST, ex.getMessage());
        redirectAttrs.addFlashAttribute("error", ex.getMessage());
        return "redirect:" + req.getHeader("Referer");
    }

    @ExceptionHandler(ComplaintNotFoundException.class)
    public Object handleNotFound(ComplaintNotFoundException ex, HttpServletRequest req,
                                  RedirectAttributes redirectAttrs) {
        log.info("Complaint not found: {}", ex.getMessage());
        if (wantsJson(req)) return jsonError(HttpStatus.NOT_FOUND, ex.getMessage());
        redirectAttrs.addFlashAttribute("error", ex.getMessage());
        return "redirect:/dashboard";
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Object handleTooLarge(HttpServletRequest req, RedirectAttributes redirectAttrs) {
        String msg = "The uploaded file is too large.";
        if (wantsJson(req)) return jsonError(HttpStatus.BAD_REQUEST, msg);
        redirectAttrs.addFlashAttribute("error", msg);
        return "redirect:" + req.getHeader("Referer");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public Object handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest req,
                                         RedirectAttributes redirectAttrs) {
        if (wantsJson(req)) return jsonError(HttpStatus.BAD_REQUEST, ex.getMessage());
        redirectAttrs.addFlashAttribute("error", ex.getMessage());
        return "redirect:" + req.getHeader("Referer");
    }

    @ExceptionHandler(Exception.class)
    public Object handleGeneric(Exception ex, HttpServletRequest req, RedirectAttributes redirectAttrs) {
        log.error("Unhandled exception on {}", req.getRequestURI(), ex);
        String msg = "Something went wrong. Please try again.";
        if (wantsJson(req)) return jsonError(HttpStatus.INTERNAL_SERVER_ERROR, msg);
        redirectAttrs.addFlashAttribute("error", msg);
        return "redirect:/dashboard";
    }
}
