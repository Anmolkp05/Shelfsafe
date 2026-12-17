package com.shelfsafe.controller;

import com.shelfsafe.dto.ClaimForm;
import com.shelfsafe.dto.PaymentForm;
import com.shelfsafe.entity.ClaimStatus;
import com.shelfsafe.security.LoggedInUser;
import com.shelfsafe.service.ReturnClaimService;
import com.shelfsafe.service.RuleBrokenException;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Batch and claim IDs come from the URL, but the shop ID always comes from the logged-in user. */
@Controller
public class ReturnClaimController {

	private final ReturnClaimService claimService;

	public ReturnClaimController(ReturnClaimService claimService) {
		this.claimService = claimService;
	}

	@GetMapping("/claims")
	String list(@AuthenticationPrincipal LoggedInUser user, @RequestParam(required = false) ClaimStatus status,
			Model model) {
		model.addAttribute("claims", claimService.list(user.getShopId(), status));
		model.addAttribute("statuses", ClaimStatus.values());
		model.addAttribute("status", status);
		return "claims/list";
	}

	@GetMapping("/batches/{batchId}/claims/new")
	String newPage(@AuthenticationPrincipal LoggedInUser user, @PathVariable Long batchId, Model model,
			RedirectAttributes redirect) {
		try {
			model.addAttribute("batch", claimService.getClaimableBatch(user.getShopId(), batchId));
		}
		catch (RuleBrokenException ex) {
			return backTo("/batches", ex, redirect);
		}
		model.addAttribute("form", new ClaimForm(null, ""));
		return "claims/new";
	}

	@PostMapping("/batches/{batchId}/claims")
	String create(@AuthenticationPrincipal LoggedInUser user, @PathVariable Long batchId,
			@Valid @ModelAttribute("form") ClaimForm form, BindingResult errors, Model model,
			RedirectAttributes redirect) {
		try {
			if (!errors.hasErrors()) {
				try {
					claimService.create(user.getShopId(), batchId, form);
					redirect.addFlashAttribute("message", "Claim created. The stock has left your shelf.");
					return "redirect:/claims";
				}
				catch (RuleBrokenException ex) {
					FormErrors.add(errors, ex);
				}
			}
			model.addAttribute("batch", claimService.getClaimableBatch(user.getShopId(), batchId));
			return "claims/new";
		}
		catch (RuleBrokenException ex) {
			// The batch cannot be claimed at all any more, so there is no form to show again.
			return backTo("/batches", ex, redirect);
		}
	}

	@GetMapping("/claims/{id}/pay")
	String payPage(@AuthenticationPrincipal LoggedInUser user, @PathVariable Long id, Model model,
			RedirectAttributes redirect) {
		try {
			model.addAttribute("claim", claimService.getPending(user.getShopId(), id));
		}
		catch (RuleBrokenException ex) {
			return backTo("/claims", ex, redirect);
		}
		model.addAttribute("form", new PaymentForm(null));
		return "claims/pay";
	}

	@PostMapping("/claims/{id}/pay")
	String pay(@AuthenticationPrincipal LoggedInUser user, @PathVariable Long id,
			@Valid @ModelAttribute("form") PaymentForm form, BindingResult errors, Model model,
			RedirectAttributes redirect) {
		try {
			if (!errors.hasErrors()) {
				try {
					claimService.pay(user.getShopId(), id, form);
					redirect.addFlashAttribute("message", "Claim marked as paid.");
					return "redirect:/claims";
				}
				catch (RuleBrokenException ex) {
					FormErrors.add(errors, ex);
				}
			}
			model.addAttribute("claim", claimService.getPending(user.getShopId(), id));
			return "claims/pay";
		}
		catch (RuleBrokenException ex) {
			return backTo("/claims", ex, redirect);
		}
	}

	@PostMapping("/claims/{id}/reject")
	String reject(@AuthenticationPrincipal LoggedInUser user, @PathVariable Long id, RedirectAttributes redirect) {
		try {
			claimService.reject(user.getShopId(), id);
		}
		catch (RuleBrokenException ex) {
			return backTo("/claims", ex, redirect);
		}
		redirect.addFlashAttribute("message", "Claim rejected. The stock is back in its batch.");
		return "redirect:/claims";
	}

	private static String backTo(String page, RuleBrokenException ex, RedirectAttributes redirect) {
		redirect.addFlashAttribute("error", ex.getMessage());
		return "redirect:" + page;
	}

}
