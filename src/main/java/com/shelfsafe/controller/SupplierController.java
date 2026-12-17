package com.shelfsafe.controller;

import com.shelfsafe.dto.SupplierForm;
import com.shelfsafe.security.LoggedInUser;
import com.shelfsafe.service.SupplierService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** The supplier ID comes from the URL, but the shop ID always comes from the logged-in user. */
@Controller
@RequestMapping("/suppliers")
public class SupplierController {

	private final SupplierService supplierService;

	public SupplierController(SupplierService supplierService) {
		this.supplierService = supplierService;
	}

	@GetMapping
	String list(@AuthenticationPrincipal LoggedInUser user, Model model) {
		model.addAttribute("suppliers", supplierService.list(user.getShopId()));
		return "suppliers/list";
	}

	@GetMapping("/new")
	String newPage(Model model) {
		model.addAttribute("form", SupplierForm.empty());
		return "suppliers/form";
	}

	@PostMapping
	String create(@AuthenticationPrincipal LoggedInUser user, @Valid @ModelAttribute("form") SupplierForm form,
			BindingResult errors, RedirectAttributes redirect) {
		if (errors.hasErrors()) {
			return "suppliers/form";
		}
		supplierService.create(user.getShopId(), form);
		redirect.addFlashAttribute("message", "Supplier added.");
		return "redirect:/suppliers";
	}

	@GetMapping("/{id}/edit")
	String editPage(@AuthenticationPrincipal LoggedInUser user, @PathVariable Long id, Model model) {
		model.addAttribute("form", SupplierForm.of(supplierService.get(user.getShopId(), id)));
		model.addAttribute("supplierId", id);
		return "suppliers/form";
	}

	@PostMapping("/{id}")
	String update(@AuthenticationPrincipal LoggedInUser user, @PathVariable Long id,
			@Valid @ModelAttribute("form") SupplierForm form, BindingResult errors, Model model,
			RedirectAttributes redirect) {
		if (errors.hasErrors()) {
			// Another shop's supplier must give 404 even when the form has mistakes.
			supplierService.get(user.getShopId(), id);
			model.addAttribute("supplierId", id);
			return "suppliers/form";
		}
		supplierService.update(user.getShopId(), id, form);
		redirect.addFlashAttribute("message", "Supplier saved.");
		return "redirect:/suppliers";
	}

	@PostMapping("/{id}/deactivate")
	String deactivate(@AuthenticationPrincipal LoggedInUser user, @PathVariable Long id,
			RedirectAttributes redirect) {
		supplierService.deactivate(user.getShopId(), id);
		redirect.addFlashAttribute("message", "Supplier deactivated.");
		return "redirect:/suppliers";
	}

	@PostMapping("/{id}/reactivate")
	String reactivate(@AuthenticationPrincipal LoggedInUser user, @PathVariable Long id,
			RedirectAttributes redirect) {
		supplierService.reactivate(user.getShopId(), id);
		redirect.addFlashAttribute("message", "Supplier reactivated.");
		return "redirect:/suppliers";
	}

}
