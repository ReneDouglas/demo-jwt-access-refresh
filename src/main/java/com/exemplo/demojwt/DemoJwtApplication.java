package com.exemplo.demojwt;

import com.exemplo.demojwt.entity.Role;
import com.exemplo.demojwt.entity.User;
import com.exemplo.demojwt.repository.RoleRepository;
import com.exemplo.demojwt.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Set;

@SpringBootApplication
@EnableScheduling   // liga os metodos @Scheduled (veja o pacote job)
public class DemoJwtApplication {

    public static void main(String[] args) {
        SpringApplication.run(DemoJwtApplication.class, args);
    }

    // Dados iniciais: as roles ADMIN e USER e dois usuarios de teste (senha "123")
    @Bean
    CommandLineRunner initData(RoleRepository roleRepository, UserRepository userRepository,
                               PasswordEncoder passwordEncoder) {
        return args -> {
            Role admin = roleRepository.save(new Role("ADMIN"));
            Role user = roleRepository.save(new Role("USER"));

            userRepository.save(new User("admin", passwordEncoder.encode("123"), Set.of(admin, user)));
            userRepository.save(new User("maria", passwordEncoder.encode("123"), Set.of(user)));
        };
    }
}
