package com.dcrms.controller;

import com.dcrms.model.Complaint;
import com.dcrms.model.User;
import com.dcrms.service.AnalyticsService;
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
@RequestMapping("/admin")
public class AdminController {

    private final ComplaintService complaintService;
    private final UserService userService;
    private final FileStorageService fileStorageService;
    private final AnalyticsService analyticsService;

    public AdminController(ComplaintService complaintService, UserService userService,
                            FileStorageService fileStorageService, AnalyticsService analyticsService) {
        this.complaintService = complaintService;
        this.userService = userService;
        this.fileStorageService = fileStorageService;
        this.analyticsService = analyticsService;
    }

    private User getCurrentUser(Authentication auth) {
        return userService.findByUsername(auth.getName())
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        model.addAttribute("allComplaints", complaintService.getAllComplaints());
        model.addAttribute("unassigned", complaintService.getUnassignedComplaints());
        model.addAttribute("statusStats", complaintService.getStatusStats());
        model.addAttribute("categoryStats", complaintService.getCategoryStats());
        model.addAttribute("staffList", userService.findAllStaff());
        model.addAttribute("totalUsers", userService.findAll().size());
        return "admin/dashboard";
    }

    @GetMapping("/complaints")
    public String allComplaints(Model model) {
        model.addAttribute("complaints", complaintService.getAllComplaints());
        model.addAttribute("statuses", Complaint.Status.values());
        return "admin/complaints";
    }

    @GetMapping("/complaint/{id}")
    public String viewComplaint(@PathVariable Long id, Model model) {
        Complaint complaint = complaintService.getById(id);
        model.addAttribute("complaint", complaint);
        model.addAttribute("timeline", complaintService.getTimeline(complaint));
        model.addAttribute("statuses", Complaint.Status.values());
        model.addAttribute("staffList", complaint.getCategory() != null
                ? userService.findStaffByDepartment(complaint.getCategory())
                : userService.findAllStaff());
        return "admin/complaint-detail";
    }

    @PostMapping("/complaint/{id}/assign")
    public String assignComplaint(@PathVariable Long id,
                                   @RequestParam Long staffId,
                                   Authentication auth,
                                   RedirectAttributes redirectAttrs) {
        User admin = getCurrentUser(auth);
        User staff = userService.findAll().stream()
                .filter(u -> u.getId().equals(staffId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Staff not found"));
        complaintService.assignComplaint(id, staff, admin);
        redirectAttrs.addFlashAttribute("success", "Complaint assigned to " + staff.getFullName());
        return "redirect:/admin/complaint/" + id;
    }

    @PostMapping("/complaint/{id}/update")
    public String updateStatus(@PathVariable Long id,
                                @RequestParam Complaint.Status status,
                                @RequestParam String message,
                                @RequestParam(required = false) MultipartFile resolutionProof,
                                @RequestParam(required = false) String resolutionDescription,
                                Authentication auth,
                                RedirectAttributes redirectAttrs) {
        User admin = getCurrentUser(auth);
        String proofPath = (resolutionProof != null && !resolutionProof.isEmpty())
                ? fileStorageService.store(resolutionProof, "resolutions")
                : null;
        complaintService.updateStatus(id, status, message, admin, proofPath, resolutionDescription);
        redirectAttrs.addFlashAttribute("success", "Status updated.");
        return "redirect:/admin/complaint/" + id;
    }

    @GetMapping("/analytics")
    public String analytics(Model model) {
        model.addAttribute("kpis", analyticsService.getKpis());
        model.addAttribute("categoryStats", complaintService.getCategoryStats());
        model.addAttribute("monthlyTrend", analyticsService.getMonthlyTrend());
        model.addAttribute("forecast", analyticsService.getForecast());
        return "admin/analytics";
    }

    @GetMapping("/users")
    public String users(Model model) {
        model.addAttribute("users", userService.findAll());
        model.addAttribute("departments", User.Department.values());
        return "admin/users";
    }

    @PostMapping("/users/staff/create")
    public String createStaff(@RequestParam String username,
                               @RequestParam String password,
                               @RequestParam String email,
                               @RequestParam String fullName,
                               @RequestParam User.Department department,
                               RedirectAttributes redirectAttrs) {
        try {
            userService.createStaff(username, password, email, fullName, department);
            redirectAttrs.addFlashAttribute("success", "Staff account created.");
        } catch (Exception e) {
            redirectAttrs.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/toggle")
    public String toggleUser(@PathVariable Long id, RedirectAttributes redirectAttrs) {
        userService.toggleUserEnabled(id);
        redirectAttrs.addFlashAttribute("success", "User status updated.");
        return "redirect:/admin/users";
    }
}
