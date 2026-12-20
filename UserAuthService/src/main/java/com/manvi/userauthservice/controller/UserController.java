package com.manvi.userauthservice.controller;


import com.manvi.userauthservice.dto.UserDto;
import com.manvi.userauthservice.model.User;
import com.manvi.userauthservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
@RequiredArgsConstructor
public class UserController {

    private final UserRepository userRepository;






    /*
     * JWT Authentication Flow for /users/me:
     *
     * 1. The client sends an HTTP request with the JWT in the
     *    Authorization header (Bearer token).
     *
     * 2. JwtAuthenticationFilter intercepts the request and extracts
     *    the JWT from the Authorization header.
     *
     * 3. The filter calls JwtService.parseToken() to verify the JWT
     *    signature using the public key, validate its claims, and
     *    extract the user ID (subject) and role.
     *
     * 4. The filter creates an Authentication object using the
     *    verified user ID and authorities (derived from the role).
     *
     * 5. The filter stores the Authentication object in the
     *    SecurityContextHolder and continues the filter chain.
     *
     * 6. Spring MVC automatically injects the authenticated
     *    Authentication object into the controller method.
     *
     * 7. The controller retrieves the user ID using
     *    authentication.getName() and fetches the corresponding
     *    User from the database using UserRepository.
     *
     * 8. If the user exists, return UserDto; otherwise, return 404.
     *
     * The controller does not need to parse or validate the JWT again
     * because authentication has already been performed at the filter level.
     *
     * UserAuthService acts as both a token issuer (generating JWTs)
     * and a resource server (validating JWTs for its protected endpoints).
     */

    @GetMapping("/users/me")
    public ResponseEntity<UserDto> me(Authentication authentication){
        //Authentication authentication: Spring hands us "who is this request", the box our filter filled.
        // getName() returns the email we put there.We do not read the email from the request body or a parameter. It comes from the verified token, so a client cannot lie about it.
        //If the token is good but the user was deleted from the database, we answer 404. A valid token proves who someone was when it was issued, not that they still exist.

        //Optional<User> optionalUser = userRepository.findByEmail(authentication.getName());
       /* authentication.getName() returns the name of the authenticated principal — the identity of the user making the current request.

                It does not necessarily return the user's actual name, username or email. Its value depends on how the Authentication object was constructed
                When generating the JWT, we set the local user ID as the subject:
               .subject(String.valueOf(user.getId()))

                */
        Optional<User> optionalUser = userRepository.findById(Long.valueOf(authentication.getName()));

        if(optionalUser.isEmpty()){
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);

        }

        UserDto dto = new UserDto();
        dto.setId(optionalUser.get().getId());
        dto.setRole(optionalUser.get().getRole());
        dto.setEmail(optionalUser.get().getEmail());


        return ResponseEntity.ok(dto);

    }


}
