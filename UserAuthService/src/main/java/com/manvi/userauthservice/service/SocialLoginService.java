package com.manvi.userauthservice.service;

import com.manvi.userauthservice.model.Role;
import com.manvi.userauthservice.model.User;
import com.manvi.userauthservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SocialLoginService {

    private final UserRepository userRepo;

    // Find the person by provider and the provider's id. Never by email ,user can update their email but provider id remains constant
    // A new person always starts as CUSTOMER. A provider cannot make anyone an ADMIN.
    public User findOrCreate(String provider, String providerUserId) {
        return userRepo.findByProviderAndProviderUserId(provider, providerUserId)
                .orElseGet(() -> {
                    User user = new User();
                    user.setProvider(provider);
                    user.setProviderUserId(providerUserId);
                    user.setRole(Role.USER);
                    return userRepo.save(user);
                });
    }
}
