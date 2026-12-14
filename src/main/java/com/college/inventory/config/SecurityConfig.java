package com.college.inventory.config;

import com.college.inventory.security.CustomAuthenticationFailureHandler;
import com.college.inventory.security.CustomAuthenticationSuccessHandler;
import com.college.inventory.security.CustomLogoutSuccessHandler;
import com.college.inventory.security.UserStatusValidationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final CustomAuthenticationSuccessHandler successHandler;
    private final CustomAuthenticationFailureHandler failureHandler;
    private final CustomLogoutSuccessHandler logoutSuccessHandler;
    private final UserStatusValidationFilter userStatusValidationFilter;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/backups/**", "/uploads/**").denyAll()
                .requestMatchers("/login", "/css/**", "/js/**", "/images/**", "/error/**").permitAll()
                .requestMatchers("/admin/**", "/categories/**", "/reports/**", "/audit/**").hasRole("GSSSR")
                .requestMatchers("/requests/approval/**").hasRole("GSSSR")
                .requestMatchers("/requests/consolidation/**", "/requests/consolidate", "/distribution/**").hasRole("IETW")
                .requestMatchers("/requests/new").hasRole("DEPARTMENT")
                .requestMatchers("/inventory/my-stock").hasRole("DEPARTMENT")
                .requestMatchers("/inventory/central/**", "/inventory/transactions/**", "/inventory/stock-book/**").hasAnyRole("IETW", "GSSSR")
                .requestMatchers("/items/new", "/items/*/edit", "/items/*/toggle-active").hasRole("GSSSR")
                .requestMatchers("/items/**").hasAnyRole("IETW", "GSSSR")
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/login")
                .loginProcessingUrl("/login")
                .successHandler(successHandler)
                .failureHandler(failureHandler)
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/logout")
                .logoutSuccessHandler(logoutSuccessHandler)
                .invalidateHttpSession(true)
                .deleteCookies("JSESSIONID")
                .permitAll()
            )
            .sessionManagement(session -> session
                .sessionFixation(fixation -> fixation.changeSessionId())
            )
            .addFilterAfter(userStatusValidationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
