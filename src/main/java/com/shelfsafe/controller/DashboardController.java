package com.shelfsafe.controller;

import com.shelfsafe.security.LoggedInUser;
import com.shelfsafe.service.DashboardService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardController {

	private final DashboardService dashboardService;

	public DashboardController(DashboardService dashboardService) {
		this.dashboardService = dashboardService;
	}

	@GetMapping("/dashboard")
	String dashboard(@AuthenticationPrincipal LoggedInUser user, Model model) {
		model.addAttribute("shopName", user.getShopName());
		model.addAttribute("dashboard", dashboardService.get(user.getShopId()));
		return "dashboard";
	}

}
