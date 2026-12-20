package com.manvi.userauthservice.controller;

import com.manvi.userauthservice.dto.UserDto;
import com.manvi.userauthservice.model.Role;
import com.manvi.userauthservice.model.User;
import com.manvi.userauthservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserControllerTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserController controller = new UserController(userRepository);

    @Test
    void me_returnsUserLookedUpByIdFromAuthenticationName() {
        User user = new User();
        user.setId(17L);
        user.setEmail("user@example.com");
        user.setRole(Role.ADMIN);
        when(userRepository.findById(17L)).thenReturn(Optional.of(user));

        ResponseEntity<UserDto> response = controller.me(
                new UsernamePasswordAuthenticationToken("17", null, List.of()));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getId()).isEqualTo(17L);
        assertThat(response.getBody().getEmail()).isEqualTo("user@example.com");
        assertThat(response.getBody().getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void me_returns404WhenUserNoLongerExists() {
        when(userRepository.findById(17L)).thenReturn(Optional.empty());

        ResponseEntity<UserDto> response = controller.me(
                new UsernamePasswordAuthenticationToken("17", null, List.of()));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNull();
    }
}
