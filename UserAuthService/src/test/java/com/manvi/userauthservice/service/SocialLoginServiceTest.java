package com.manvi.userauthservice.service;

import com.manvi.userauthservice.model.Role;
import com.manvi.userauthservice.model.User;
import com.manvi.userauthservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SocialLoginServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final SocialLoginService service = new SocialLoginService(userRepository);

    @Test
    void findOrCreate_returnsExistingUserWithoutSaving() {
        User existing = new User();
        existing.setId(3L);
        existing.setProvider("github");
        existing.setProviderUserId("gh-123");
        existing.setRole(Role.USER);
        when(userRepository.findByProviderAndProviderUserId("github", "gh-123"))
                .thenReturn(Optional.of(existing));

        User result = service.findOrCreate("github", "gh-123");

        assertThat(result).isSameAs(existing);
        verify(userRepository, never()).save(any());
    }

    @Test
    void findOrCreate_createsNewUserWithUserRole() {
        when(userRepository.findByProviderAndProviderUserId("google", "sub-9"))
                .thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User result = service.findOrCreate("google", "sub-9");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getProvider()).isEqualTo("google");
        assertThat(saved.getProviderUserId()).isEqualTo("sub-9");
        assertThat(saved.getRole()).isEqualTo(Role.USER);
        assertThat(result).isSameAs(saved);
    }
}
