package com.dcrms.service;

import com.dcrms.model.User;
import com.dcrms.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public User registerCitizen(String username, String password, String email,
                                 String fullName, String phone, String address) {
        if (userRepository.existsByUsername(username)) {
            throw new IllegalArgumentException("Username already taken");
        }
        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email already registered");
        }
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setEmail(email);
        user.setFullName(fullName);
        user.setPhone(phone);
        user.setAddress(address);
        user.setRole(User.Role.CITIZEN);
        return userRepository.save(user);
    }

    public User createStaff(String username, String password, String email,
                             String fullName, User.Department department) {
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setEmail(email);
        user.setFullName(fullName);
        user.setRole(User.Role.STAFF);
        user.setDepartment(department);
        return userRepository.save(user);
    }

    public Optional<User> findByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    public List<User> findAllStaff() {
        return userRepository.findByRole(User.Role.STAFF);
    }

    public List<User> findAllCitizens() {
        return userRepository.findByRole(User.Role.CITIZEN);
    }

    public List<User> findStaffByDepartment(User.Department department) {
        return userRepository.findByRoleAndDepartment(User.Role.STAFF, department);
    }

    public List<User> findAll() {
        return userRepository.findAll();
    }

    public void toggleUserEnabled(Long userId) {
        userRepository.findById(userId).ifPresent(user -> {
            user.setEnabled(!user.isEnabled());
            userRepository.save(user);
        });
    }

    public User save(User user) {
        return userRepository.save(user);
    }
}
