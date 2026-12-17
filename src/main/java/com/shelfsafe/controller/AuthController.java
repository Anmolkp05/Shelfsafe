package com.shelfsafe.controller;

import java.nio.charset.StandardCharsets;

import com.shelfsafe.dto.RegistrationForm;
import com.shelfsafe.security.LoggedInUser;
import com.shelfsafe.security.LoginAttempts;
import com.shelfsafe.security.LoginStatus;
import com.shelfsafe.service.EmailAlreadyRegisteredException;
import com.shelfsafe.service.RegistrationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.SessionAttribute;

/** Shows the login and register pages. Spring Security itself handles POST /login and POST /logout. */
@Controller
public class AuthController {

	/** BCrypt cannot use more than 72 bytes. */
	private static final int MAX_PASSWORD_BYTES = 72;

	private final RegistrationService registrationService;

	private final LoginAttempts loginAttempts;

	public AuthController(RegistrationService registrationService, LoginAttempts loginAttempts) {
		this.registrationService = registrationService;
		this.loginAttempts = loginAttempts;
	}

	/** Works out the time left each time the page opens, so refreshing cannot change it. */
	@GetMapping("/login")
	String login(@AuthenticationPrincipal LoggedInUser user,
			@SessionAttribute(name = "loginEmail", required = false) String lastEmail, HttpServletRequest request,
			Model model) {
		if (user != null) {
			return "redirect:/dashboard";
		}
		model.addAttribute("attempts", lastEmail == null ? LoginStatus.NONE
				: loginAttempts.status(lastEmail, request.getRemoteAddr()));
		return "login";
	}

	@GetMapping("/register")
	String registerPage(@AuthenticationPrincipal LoggedInUser user, Model model) {
		if (user != null) {
			return "redirect:/dashboard";
		}
		model.addAttribute("form", RegistrationForm.empty());
		return "register";
	}

	@PostMapping("/register")
	String register(@Valid @ModelAttribute("form") RegistrationForm form, BindingResult errors) {
		checkPassword(form, errors);
		if (errors.hasErrors()) {
			return "register";
		}
		try {
			registrationService.register(form);
		}
		catch (EmailAlreadyRegisteredException ex) {
			errors.rejectValue("email", "duplicate", "This email is already registered. Please log in instead.");
			return "register";
		}
		return "redirect:/login?registered";
	}

	private static void checkPassword(RegistrationForm form, BindingResult errors) {
		if (form.password() == null) {
			return;
		}
		if (form.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
			errors.rejectValue("password", "tooLong", "Password is too long. Use at most 72 characters");
		}
		if (!form.password().equals(form.confirmPassword())) {
			errors.rejectValue("confirmPassword", "mismatch", "Passwords do not match");
		}
	}

}
