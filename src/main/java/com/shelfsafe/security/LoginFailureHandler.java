package com.shelfsafe.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

/**
 * Every failed login goes to the same address, so nobody can find out which emails are registered. The session
 * remembers only the email that was typed, so the login page can ask LoginAttempts what to show.
 */
@Component
class LoginFailureHandler implements AuthenticationFailureHandler {

	private final DefaultRedirectStrategy redirect = new DefaultRedirectStrategy();

	@Override
	public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException ex) throws IOException {
		String email = request.getParameter("email");
		request.getSession().setAttribute("loginEmail", LoginAttempts.shorten(email == null ? "" : email));
		redirect.sendRedirect(request, response, "/login?error");
	}

}
