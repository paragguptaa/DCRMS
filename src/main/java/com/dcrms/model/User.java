package com.dcrms.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(unique = true)
    private String username;

    @NotBlank
    private String password;

    @Email
    @Column(unique = true)
    private String email;

    @NotBlank
    private String fullName;

    private String phone;
    private String address;

    @Enumerated(EnumType.STRING)
    private Role role = Role.CITIZEN;

    @Enumerated(EnumType.STRING)
    private Department department;

    private boolean enabled = true;
    private LocalDateTime createdAt = LocalDateTime.now();

    @OneToMany(mappedBy = "complainant", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<Complaint> complaints = new ArrayList<>();

    @OneToMany(mappedBy = "assignedTo", fetch = FetchType.LAZY)
    private List<Complaint> assignedComplaints = new ArrayList<>();

    public enum Role { CITIZEN, STAFF, ADMIN }
    public enum Department { WATER_SUPPLY, ELECTRICITY, ROADS, SANITATION, HEALTH, EDUCATION, GENERAL }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String u) { this.username = u; }
    public String getPassword() { return password; }
    public void setPassword(String p) { this.password = p; }
    public String getEmail() { return email; }
    public void setEmail(String e) { this.email = e; }
    public String getFullName() { return fullName; }
    public void setFullName(String n) { this.fullName = n; }
    public String getPhone() { return phone; }
    public void setPhone(String p) { this.phone = p; }
    public String getAddress() { return address; }
    public void setAddress(String a) { this.address = a; }
    public Role getRole() { return role; }
    public void setRole(Role r) { this.role = r; }
    public Department getDepartment() { return department; }
    public void setDepartment(Department d) { this.department = d; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean e) { this.enabled = e; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime t) { this.createdAt = t; }
    public List<Complaint> getComplaints() { return complaints; }
    public List<Complaint> getAssignedComplaints() { return assignedComplaints; }
}
