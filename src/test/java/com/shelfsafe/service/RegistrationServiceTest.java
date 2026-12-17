package com.shelfsafe.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.shelfsafe.dto.RegistrationForm;
import com.shelfsafe.entity.Shop;
import com.shelfsafe.entity.User;
import com.shelfsafe.repository.ShopRepository;
import com.shelfsafe.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {

	@Mock
	ShopRepository shops;

	@Mock
	UserRepository users;

	// Strength 4 is the fastest BCrypt setting. Only tests use it.
	BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);

	RegistrationService service;

	@BeforeEach
	void setUp() {
		service = new RegistrationService(shops, users, encoder);
	}

	@Test
	void savesCleanEmailAndHashedPassword() {
		when(shops.save(any(Shop.class))).thenAnswer(call -> call.getArgument(0));

		service.register(form(" Asha@Shop.IN "));

		ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
		verify(users).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getEmail()).isEqualTo("asha@shop.in");
		assertThat(saved.getValue().getShop().getName()).isEqualTo("Asha Stores");
		assertThat(saved.getValue().getPasswordHash()).isNotEqualTo("test-pass-123");
		assertThat(encoder.matches("test-pass-123", saved.getValue().getPasswordHash())).isTrue();
	}

	@Test
	void savesNothingWhenEmailIsTaken() {
		when(users.existsByEmail("asha@shop.in")).thenReturn(true);

		assertThatThrownBy(() -> service.register(form("ASHA@shop.in")))
				.isInstanceOf(EmailAlreadyRegisteredException.class);

		verify(shops, never()).save(any());
		verify(users, never()).saveAndFlush(any());
	}

	@Test
	void formNeverPrintsPasswords() {
		assertThat(form("asha@shop.in").toString()).doesNotContain("test-pass-123");
	}

	private static RegistrationForm form(String email) {
		return new RegistrationForm("Asha Stores", "", "Asha", email, "test-pass-123", "test-pass-123");
	}

}
