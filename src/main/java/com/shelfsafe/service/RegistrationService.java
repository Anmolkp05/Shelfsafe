package com.shelfsafe.service;

import com.shelfsafe.dto.RegistrationForm;
import com.shelfsafe.entity.Shop;
import com.shelfsafe.entity.User;
import com.shelfsafe.repository.ShopRepository;
import com.shelfsafe.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {

	private final ShopRepository shops;

	private final UserRepository users;

	private final PasswordEncoder passwordEncoder;

	public RegistrationService(ShopRepository shops, UserRepository users, PasswordEncoder passwordEncoder) {
		this.shops = shops;
		this.users = users;
		this.passwordEncoder = passwordEncoder;
	}

	/** One transaction: if saving the user fails, the shop is undone too. */
	@Transactional
	public void register(RegistrationForm form) {
		if (users.existsByEmail(User.normalizeEmail(form.email()))) {
			throw new EmailAlreadyRegisteredException();
		}
		String passwordHash = passwordEncoder.encode(form.password());
		Shop shop = shops.save(new Shop(form.shopName().strip(), emptyToNull(form.phone())));
		try {
			users.saveAndFlush(new User(shop, form.fullName().strip(), form.email(), passwordHash));
		}
		catch (DataIntegrityViolationException ex) {
			// Two people can submit the same email at the same moment. The database's unique rule catches that.
			if (isDuplicateEmail(ex)) {
				throw new EmailAlreadyRegisteredException();
			}
			throw ex;
		}
	}

	private static boolean isDuplicateEmail(DataIntegrityViolationException ex) {
		String message = ex.getMostSpecificCause().getMessage();
		return message != null && message.contains("uk_users_email");
	}

	private static String emptyToNull(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}

}
