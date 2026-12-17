package com.shelfsafe.security;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.stereotype.Component;

/** Spring Security's normal email and password check, with a limit on wrong attempts in front of it. */
@Component
class LimitedLoginProvider extends DaoAuthenticationProvider {

	private final LoginAttempts attempts;

	LimitedLoginProvider(LoginUserService users, PasswordEncoder passwordEncoder, LoginAttempts attempts) {
		super(users);
		setPasswordEncoder(passwordEncoder);
		this.attempts = attempts;
	}

	@Override
	public Authentication authenticate(Authentication login) throws AuthenticationException {
		String email = login.getName();
		String ipAddress = ipAddress(login);
		if (!attempts.start(email, ipAddress)) {
			// Thrown before the user is looked up, so a blocked pair learns nothing, even with the right password.
			throw new LockedException("Too many wrong login attempts");
		}
		try {
			Authentication result = super.authenticate(login);
			attempts.reset(email, ipAddress);
			return result;
		}
		catch (BadCredentialsException ex) {
			throw ex; // wrong email or wrong password: the attempt stays counted
		}
		catch (RuntimeException ex) {
			attempts.takeBack(email, ipAddress);
			throw ex;
		}
	}

	/** The address of the connection itself. Headers such as X-Forwarded-For are ignored, as anyone can fake them. */
	private static String ipAddress(Authentication login) {
		return login.getDetails() instanceof WebAuthenticationDetails details ? details.getRemoteAddress() : "";
	}

}
