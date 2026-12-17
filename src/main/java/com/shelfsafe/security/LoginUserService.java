package com.shelfsafe.security;

import com.shelfsafe.entity.User;
import com.shelfsafe.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Spring Security calls this during login to find the user. It then checks the password itself. */
@Service
public class LoginUserService implements UserDetailsService {

	private final UserRepository users;

	public LoginUserService(UserRepository users) {
		this.users = users;
	}

	@Override
	public UserDetails loadUserByUsername(String email) {
		String normalized = User.normalizeEmail(email);
		return users.findByEmail(normalized)
				// MySQL also matches "äsha@shop.in" to "asha@shop.in". Each spelling would get its own login attempts.
				.filter(user -> user.getEmail().equals(normalized))
				.map(LoggedInUser::new)
				.orElseThrow(() -> new UsernameNotFoundException("User not found"));
	}

}
