package com.dcrms.controller;

import com.dcrms.exception.ComplaintNotFoundException;
import com.dcrms.model.Complaint;
import com.dcrms.model.User;
import com.dcrms.service.ComplaintService;
import com.dcrms.service.FileStorageService;
import com.dcrms.service.UserService;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Streams citizen-uploaded complaint photos and staff-uploaded resolution proofs.
 * Files live outside /static so this is the ONLY way to reach them, and access is
 * gated by the same ownership rules the existing view-complaint pages already use:
 * a citizen may only see files on their own complaints, staff only on assigned
 * complaints, admin may see everything.
 */
@Controller
@RequestMapping("/files")
public class FileServeController {

    private final ComplaintService complaintService;
    private final UserService userService;
    private final FileStorageService fileStorageService;

    public FileServeController(ComplaintService complaintService, UserService userService,
                                FileStorageService fileStorageService) {
        this.complaintService = complaintService;
        this.userService = userService;
        this.fileStorageService = fileStorageService;
    }

    private User currentUser(Authentication auth) {
        return userService.findByUsername(auth.getName())
                .orElseThrow(() -> new ComplaintNotFoundException("User not found"));
    }

    private void assertCanView(Complaint complaint, User user) {
        boolean allowed = switch (user.getRole()) {
            case ADMIN -> true;
            case STAFF -> complaint.getAssignedTo() != null
                    && complaint.getAssignedTo().getId().equals(user.getId());
            case CITIZEN -> complaint.getComplainant().getId().equals(user.getId());
        };
        if (!allowed) {
            throw new ComplaintNotFoundException("Complaint not found");
        }
    }

    @GetMapping("/complaint/{id}/image")
    public ResponseEntity<Resource> complaintImage(@PathVariable Long id, Authentication auth) {
        Complaint complaint = complaintService.getById(id);
        assertCanView(complaint, currentUser(auth));
        if (complaint.getImagePath() == null) {
            throw new ComplaintNotFoundException("No image on this complaint");
        }
        return serve(complaint.getImagePath());
    }

    @GetMapping("/complaint/{id}/resolution-proof")
    public ResponseEntity<Resource> resolutionProof(@PathVariable Long id, Authentication auth) {
        Complaint complaint = complaintService.getById(id);
        assertCanView(complaint, currentUser(auth));
        if (complaint.getResolutionProofPath() == null) {
            throw new ComplaintNotFoundException("No resolution proof on this complaint");
        }
        return serve(complaint.getResolutionProofPath());
    }

    private ResponseEntity<Resource> serve(String relativeKey) {
        try {
            Path path = fileStorageService.resolve(relativeKey);
            Resource resource = new UrlResource(path.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new ComplaintNotFoundException("File not found");
            }
            String contentType = Files.probeContentType(path);
            return ResponseEntity.ok()
                    .contentType(contentType != null ? MediaType.parseMediaType(contentType) : MediaType.APPLICATION_OCTET_STREAM)
                    .body(resource);
        } catch (MalformedURLException e) {
            throw new ComplaintNotFoundException("File not found");
        } catch (IOException e) {
            throw new ComplaintNotFoundException("Could not read file");
        }
    }
}
