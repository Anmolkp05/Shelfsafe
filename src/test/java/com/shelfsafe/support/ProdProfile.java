package com.shelfsafe.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/**
 * Runs a test with the prod settings on shelfsafe_test. Two things must differ on a local MySQL: its certificate
 * cannot be checked, and Hibernate's table check needs a list that only TiDB has.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ActiveProfiles("prod")
@TestPropertySource(properties = {
		"spring.datasource.url=jdbc:mysql://localhost:3306/shelfsafe_test",
		"spring.datasource.username=shelfsafe_app",
		"spring.datasource.hikari.data-source-properties.sslMode=REQUIRED",
		"spring.jpa.hibernate.ddl-auto=none" })
public @interface ProdProfile {
}
