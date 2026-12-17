package com.shelfsafe.repository;

import java.util.Optional;

import com.shelfsafe.entity.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

	boolean existsByEmail(String email);

	/** Loads the user and their shop in one query. */
	@EntityGraph(attributePaths = "shop")
	Optional<User> findByEmail(String email);

}
