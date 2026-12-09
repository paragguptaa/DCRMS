package com.dcrms.controller;

import com.dcrms.exception.ComplaintNotFoundException;
import com.dcrms.model.Complaint;
import com.dcrms.model.User;
import com.dcrms.service.ComplaintService;
import com.dcrms.service.FileStorageService;
import com.dcrms.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/citizen")
public class CitizenController {

    private static final Logger log = LoggerFactory.getLogger(CitizenController.class);

    private final ComplaintService complaintService;
    private final UserService userService;
    private final FileStorageService fileStorageService;

    public CitizenController(ComplaintService complaintService, UserService userService,
                              FileStorageService fileStorageService) {
        this.complaintService = complaintService;
        this.userService = userService;
        this.fileStorageService = fileStorageService;
    }

    private User getCurrentUser(Authentication auth) {
        return userService.findByUsername(auth.getName())
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    @GetMapping("/dashboard")
    public String dashboard(Authentication auth, Model model) {
        User user = getCurrentUser(auth);
        var complaints = complaintService.getComplaintsByUser(user);
        model.addAttribute("user", user);
        model.addAttribute("complaints", complaints);
        model.addAttribute("totalCount", complaints.size());
        model.addAttribute("pendingCount", complaints.stream()
                .filter(c -> c.getStatus() != Complaint.Status.RESOLVED &&
                             c.getStatus() != Complaint.Status.CLOSED).count());
        model.addAttribute("resolvedCount", complaints.stream()
                .filter(c -> c.getStatus() == Complaint.Status.RESOLVED ||
                             c.getStatus() == Complaint.Status.CLOSED).count());
        return "citizen/dashboard";
    }

    @GetMapping("/complaint/new")
    public String newComplaintForm(Model model) {
        model.addAttribute("departments", User.Department.values());
        model.addAttribute("priorities", Complaint.Priority.values());
        return "citizen/new-complaint";
    }

    @PostMapping("/complaint/new")
    public String submitComplaint(@RequestParam String title,
                                   @RequestParam String description,
                                   @RequestParam User.Department category,
                                   @RequestParam(required = false) String location,
                                   @RequestParam Complaint.Priority priority,
                                   @RequestParam(required = false) MultipartFile image,
                                   @RequestParam(required = false) Double latitude,
                                   @RequestParam(required = false) Double longitude,
                                   @RequestParam(required = false) String predictedCategory,
                                   @RequestParam(required = false) Double predictionConfidence,
                                   @RequestParam(required = false) Long duplicateOfId,
                                   Authentication auth,
                                   RedirectAttributes redirectAttrs) {
        User user = getCurrentUser(auth);

        // A photo and a location are mandatory - checked here, not just in the browser.
        if (location == null || location.isBlank()) {
            redirectAttrs.addFlashAttribute("error",
                    "Please provide the location of the issue before submitting your complaint.");
            return "redirect:/citizen/complaint/new";
        }
        if (image == null || image.isEmpty()) {
            redirectAttrs.addFlashAttribute("error",
                    "Please upload a photo of the issue before submitting your complaint.");
            return "redirect:/citizen/complaint/new";
        }
        location = location.trim();

        String imagePath = fileStorageService.store(image, "complaints");

        Complaint duplicateOf = null;
        if (duplicateOfId != null) {
            try {
                duplicateOf = complaintService.getById(duplicateOfId);
            } catch (ComplaintNotFoundException | IllegalArgumentException e) {
                log.warn("Ignoring unknown duplicateOfId {} on new complaint", duplicateOfId);
            }
        }

        Complaint c = complaintService.submitComplaint(title, description, category, location, priority, user,
                latitude, longitude, imagePath, predictedCategory, predictionConfidence, duplicateOf);
        redirectAttrs.addFlashAttribute("success",
                "Complaint submitted! Your ticket: " + c.getTicketNumber());
        return "redirect:/citizen/dashboard";
    }

    @GetMapping("/complaint/{id}")
    public String viewComplaint(@PathVariable Long id, Authentication auth, Model model) {
        User user = getCurrentUser(auth);
        Complaint complaint = complaintService.getById(id);
        if (!complaint.getComplainant().getId().equals(user.getId())) {
            return "redirect:/citizen/dashboard";
        }
        model.addAttribute("complaint", complaint);
        model.addAttribute("timeline", complaintService.getTimeline(complaint));
        model.addAttribute("user", user);
        return "citizen/complaint-detail";
    }

    @PostMapping("/complaint/{id}/feedback")
    public String submitFeedback(@PathVariable Long id,
                                  @RequestParam int rating,
                                  @RequestParam String feedback,
                                  Authentication auth,
                                  RedirectAttributes redirectAttrs) {
        User user = getCurrentUser(auth);
        complaintService.submitFeedback(id, rating, feedback, user);
        redirectAttrs.addFlashAttribute("success", "Thank you for your feedback!");
        return "redirect:/citizen/complaint/" + id;
    }

    @GetMapping("/track")
    public String trackPage() {
        return "citizen/track";
    }

    @PostMapping("/track")
    public String trackComplaint(@RequestParam String ticketNumber, Model model) {
        var opt = complaintService.findByTicket(ticketNumber.trim());
        if (opt.isPresent()) {
            model.addAttribute("complaint", opt.get());
            model.addAttribute("timeline", complaintService.getTimeline(opt.get()));
        } else {
            model.addAttribute("error", "No complaint found with ticket: " + ticketNumber);
        }
        return "citizen/track";
    }
}
