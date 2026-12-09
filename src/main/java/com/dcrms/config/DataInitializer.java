package com.dcrms.config;

import com.dcrms.model.Complaint;
import com.dcrms.model.User;
import com.dcrms.repository.UserRepository;
import com.dcrms.service.ComplaintService;
import com.dcrms.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

@Component
public class DataInitializer implements CommandLineRunner {

    // A minimal 1x1 PNG used only to seed a realistic-looking demo resolution proof file,
    // so the "View Proof Image" link on the seeded RESOLVED complaint actually resolves.
    private static final String PLACEHOLDER_PNG_BASE64 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";

    private final UserRepository userRepository;
    private final UserService userService;
    private final ComplaintService complaintService;
    private final PasswordEncoder passwordEncoder;
    private final String uploadDir;

    public DataInitializer(UserRepository userRepository, UserService userService,
                            ComplaintService complaintService, PasswordEncoder passwordEncoder,
                            @Value("${dcrms.upload.dir}") String uploadDir) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.complaintService = complaintService;
        this.passwordEncoder = passwordEncoder;
        this.uploadDir = uploadDir;
    }

    @Override
    public void run(String... args) {
        // Skip seeding if data already exists (persistent DB in production restarts)
        if (userRepository.count() > 0) {
            return;
        }

        // Admin
        User admin = new User();
        admin.setUsername("admin");
        admin.setPassword(passwordEncoder.encode("admin123"));
        admin.setEmail("admin@dcrms.gov");
        admin.setFullName("System Administrator");
        admin.setRole(User.Role.ADMIN);
        userRepository.save(admin);

        // Staff members
        User staffWater = userService.createStaff("staff_water", "staff123", "water@dcrms.gov",
                "Rajesh Kumar", User.Department.WATER_SUPPLY);
        userService.createStaff("staff_elec", "staff123", "elec@dcrms.gov",
                "Priya Sharma", User.Department.ELECTRICITY);
        userService.createStaff("staff_roads", "staff123", "roads@dcrms.gov",
                "Amit Singh", User.Department.ROADS);

        // Citizens
        User citizen1 = userService.registerCitizen("rahul", "citizen123", "rahul@gmail.com",
                "Rahul Verma", "9876543210", "12, MG Road, Delhi");
        User citizen2 = userService.registerCitizen("sunita", "citizen123", "sunita@gmail.com",
                "Sunita Devi", "9812345678", "45, Sector 7, Noida");

        // Sample complaints
        Complaint c1 = complaintService.submitComplaint(
                "Water supply disrupted for 3 days",
                "No water supply in our locality since Monday morning. Residents are facing severe hardship.",
                User.Department.WATER_SUPPLY, "Sector 12, Block B", Complaint.Priority.HIGH, citizen1);

        Complaint c2 = complaintService.submitComplaint(
                "Street lights not working",
                "All street lights on MG Road have been non-functional for 2 weeks causing safety issues at night.",
                User.Department.ELECTRICITY, "MG Road", Complaint.Priority.MEDIUM, citizen2);

        complaintService.submitComplaint(
                "Pothole on main road causing accidents",
                "Large pothole near school zone. Two motorcycles have already fallen. Urgent repair needed.",
                User.Department.ROADS, "NH-48 Near DAV School", Complaint.Priority.URGENT, citizen1);

        // Assign and progress one complaint
        complaintService.assignComplaint(c1.getId(), staffWater, admin);
        complaintService.updateStatus(c1.getId(), Complaint.Status.IN_PROGRESS,
                "Team dispatched. Work in progress.", staffWater);

        // Resolve another - seed a placeholder proof file so RESOLVED is allowed
        // (resolution proof is now required before a complaint can be marked RESOLVED)
        String demoProofPath = seedDemoResolutionProof();
        User staffElec = userService.findByUsername("staff_elec").get();
        complaintService.assignComplaint(c2.getId(), staffElec, admin);
        if (demoProofPath != null) {
            complaintService.updateStatus(c2.getId(), Complaint.Status.RESOLVED,
                    "All street lights replaced and tested.", staffElec,
                    demoProofPath, "Replaced all non-functional street light fixtures on MG Road.");
            complaintService.submitFeedback(c2.getId(), 4, "Work done promptly, satisfied!", citizen2);
        } else {
            complaintService.updateStatus(c2.getId(), Complaint.Status.IN_PROGRESS,
                    "Team dispatched.", staffElec);
        }

        System.out.println("\n========================================");
        printDemoBanner();
    }

    /** Writes a tiny placeholder image into the resolutions upload folder for the demo data. */
    private String seedDemoResolutionProof() {
        try {
            Path folder = Path.of(uploadDir, "resolutions");
            Files.createDirectories(folder);
            Path file = folder.resolve("demo-seed-resolution.png");
            if (!Files.exists(file)) {
                Files.write(file, Base64.getDecoder().decode(PLACEHOLDER_PNG_BASE64));
            }
            return "resolutions/demo-seed-resolution.png";
        } catch (IOException e) {
            // Non-fatal: demo data still loads, the seeded complaint just won't have a
            // viewable proof image link.
            return null;
        }
    }

    private void printDemoBanner() {
        System.out.println("  DCRMS Demo Data Loaded Successfully!");
        System.out.println("========================================");
        System.out.println("  Admin  : admin / admin123");
        System.out.println("  Staff  : staff_water / staff123");
        System.out.println("  Staff  : staff_elec / staff123");
        System.out.println("  Citizen: rahul / citizen123");
        System.out.println("  Citizen: sunita / citizen123");
        System.out.println("  URL    : http://localhost:8080");
        System.out.println("========================================\n");
    }
}
