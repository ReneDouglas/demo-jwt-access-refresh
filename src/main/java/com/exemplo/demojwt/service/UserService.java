package com.exemplo.demojwt.service;

import com.exemplo.demojwt.dto.UserRequest;
import com.exemplo.demojwt.entity.Role;
import com.exemplo.demojwt.entity.User;
import com.exemplo.demojwt.repository.RoleRepository;
import com.exemplo.demojwt.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class UserService implements UserDetailsService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, RoleRepository roleRepository,
                       PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    // Chamado pelo Spring Security no login: busca o usuario no banco e devolve um UserDetails
    // (usuario + hash da senha + roles) para ele conferir a senha.
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario nao encontrado: " + username));

        // User do Spring Security (nome completo para nao confundir com a nossa entidade User)
        return org.springframework.security.core.userdetails.User
                .withUsername(user.getUsername())
                .password(user.getPassword())
                .roles(user.getRoleNames().toArray(new String[0]))
                .build();
    }

    public User findByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario nao encontrado"));
    }

    public List<User> findAll() {
        return userRepository.findAll();
    }

    public User create(UserRequest request) {
        if (isBlank(request.username()) || isBlank(request.password())
                || request.roles() == null || request.roles().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe username, password e roles");
        }
        if (userRepository.existsByUsername(request.username())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username ja existe");
        }

        Set<Role> roles = new HashSet<>();
        for (String roleName : request.roles()) {
            Role role = roleRepository.findByName(roleName)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role invalida: " + roleName));
            roles.add(role);
        }

        User user = new User(request.username(), passwordEncoder.encode(request.password()), roles);
        return userRepository.save(user);
    }

    private boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
