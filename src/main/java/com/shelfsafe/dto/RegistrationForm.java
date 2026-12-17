package com.shelfsafe.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegistrationForm(
		@NotBlank(message = "Enter your shop name")
		@Size(max = 100, message = "Shop name can have at most 100 characters")
		String shopName,

		@Pattern(regexp = "|[0-9+ -]{10,15}", message = "Enter a valid phone number, or leave it empty")
		String phone,

		@NotBlank(message = "Enter your name")
		@Size(max = 100, message = "Name can have at most 100 characters")
		String fullName,

		@NotBlank(message = "Enter your email")
		@Email(message = "Enter a valid email")
		@Size(max = 254, message = "Email is too long")
		String email,

		@NotNull(message = "Enter a password")
		@Size(min = 8, message = "Password must have at least 8 characters")
		String password,

		String confirmPassword) {

	public static RegistrationForm empty() {
		return new RegistrationForm("", "", "", "", "", "");
	}

	/** A record normally prints every field. This keeps the passwords out of logs. */
	@Override
	public String toString() {
		return "RegistrationForm[values hidden]";
	}

}
