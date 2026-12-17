package com.shelfsafe.config;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

@Configuration
public class SecurityConfig {

	/**
	 * Pages are private by default. Only the paths listed here are public.
	 * CSRF protection is on because Spring Security enables it unless we turn it off.
	 */
	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationFailureHandler loginFailureHandler)
			throws Exception {
		http.authorizeHttpRequests(requests -> requests
				// Lets Spring render a template or the error page after the first check.
				.dispatcherTypeMatchers(DispatcherType.FORWARD, DispatcherType.ERROR).permitAll()
				.requestMatchers("/", "/register", "/login", "/health", "/webjars/**").permitAll()
				.anyRequest().authenticated());
		http.formLogin(login -> login
				.loginPage("/login")
				.usernameParameter("email")
				.defaultSuccessUrl("/dashboard")
				.failureHandler(loginFailureHandler));
		http.logout(logout -> logout.logoutSuccessUrl("/login?logout"));
		return http.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

}
