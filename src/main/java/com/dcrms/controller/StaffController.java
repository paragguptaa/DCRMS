package com.dcrms.controller;

import com.dcrms.model.Complaint;
import com.dcrms.model.User;
import com.dcrms.service.ComplaintService;
import com.dcrms.service.FileStorageService;
import com.dcrms.service.UserService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/staff")
public class StaffController {

    private final ComplaintService complaintService;
    private final UserService userService;
    private final FileStorageService fileStorageService;

    public StaffController(ComplaintService complaintService, UserService userService,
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
        User staff = getCurrentUser(auth);
        var assigned = complaintService.getComplaintsAssignedTo(staff);
        model.addAttribute("user", staff);
        model.addAttribute("complaints", assigned);
        model.addAttribute("pendingCount", assigned.stream()
                .filter(c -> c.getStatus() == Complaint.Status.UNDER_REVIEW ||
                             c.getStatus() == Complaint.Status.IN_PROGRESS).count());
        model.addAttribute("resolvedCount", assigned.stream()
                .filter(c -> c.getStatus() == Complaint.Status.RESOLVED ||
                             c.getStatus() == Complaint.Status.CLOSED).count());
        model.addAttribute("statuses", Complaint.Status.values());
        return "staff/dashboard";
    }

    @GetMapping("/complaint/{id}")
    public String viewComplaint(@PathVariable Long id, Authentication auth, Model model) {
        Complaint complaint = complaintService.getById(id);
        model.addAttribute("complaint", complaint);
        model.addAttribute("timeline", complaintService.getTimeline(complaint));
        model.addAttribute("statuses", Complaint.Status.values());
        model.addAttribute("user", getCurrentUser(auth));
        return "staff/complaint-detail";
    }

    @PostMapping("/complaint/{id}/update")
    public String updateStatus(@PathVariable Long id,
                                @RequestParam Complaint.Status status,
                                @RequestParam String message,
                                @RequestParam(required = false) MultipartFile resolutionProof,
                                @RequestParam(required = false) String resolutionDescription,
                                Authentication auth,
                                RedirectAttributes redirectAttrs) {
        User staff = getCurrentUser(auth);
        String proofPath = (resolutionProof != null && !resolutionProof.isEmpty())
                ? fileStorageService.store(resolutionProof, "resolutions")
                : null;
        complaintService.updateStatus(id, status, message, staff, proofPath, resolutionDescription);
        redirectAttrs.addFlashAttribute("success", "Complaint status updated.");
        return "redirect:/staff/complaint/" + id;
    }
}
