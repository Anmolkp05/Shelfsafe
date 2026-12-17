package com.shelfsafe.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import com.shelfsafe.dto.BatchForm;
import com.shelfsafe.dto.BatchView;
import com.shelfsafe.dto.StockFilter;
import com.shelfsafe.dto.SupplierView;
import com.shelfsafe.security.LoggedInUser;
import com.shelfsafe.service.RuleBrokenException;
import com.shelfsafe.service.StockBatchService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** The batch ID comes from the URL, but the shop ID always comes from the logged-in user. */
@Controller
@RequestMapping("/batches")
public class StockBatchController {

	private final StockBatchService batchService;

	private final SupplierService supplierService;

	public StockBatchController(StockBatchService batchService, SupplierService supplierService) {
		this.batchService = batchService;
		this.supplierService = supplierService;
	}

	@GetMapping
	String list(@AuthenticationPrincipal LoggedInUser user, @RequestParam(required = false) StockFilter status,
			@RequestParam(required = false) Long supplierId, @RequestParam(defaultValue = "") String product,
			Model model) {
		model.addAttribute("batches", batchService.list(user.getShopId(), status, supplierId, product));
		model.addAttribute("suppliers", supplierService.list(user.getShopId()));
		model.addAttribute("statuses", StockFilter.values());
		model.addAttribute("status", status);
		model.addAttribute("supplierId", supplierId);
		model.addAttribute("product", product);
		return "batches/list";
	}

	/** "Restock" sends the ID of the old batch, to fill in the form. Saving always creates a new batch. */
	@GetMapping("/new")
	String newPage(@AuthenticationPrincipal LoggedInUser user, @RequestParam(required = false) Long restock,
			Model model) {
		BatchForm form = restock == null ? BatchForm.empty() : batchService.restockForm(user.getShopId(), restock);
		model.addAttribute("form", form);
		model.addAttribute("restocking", restock != null);
		return formPage(user, null, model);
	}

	@PostMapping
	String create(@AuthenticationPrincipal LoggedInUser user, @Valid @ModelAttribute("form") BatchForm form,
			BindingResult errors, Model model, RedirectAttributes redirect) {
		checkYear(form, errors);
		if (!errors.hasErrors()) {
			try {
				batchService.create(user.getShopId(), form);
				redirect.addFlashAttribute("message", "Batch added.");
				return "redirect:/batches";
			}
			catch (RuleBrokenException ex) {
				FormErrors.add(errors, ex);
			}
		}
		return formPage(user, null, model);
	}

	@GetMapping("/{id}/edit")
	String editPage(@AuthenticationPrincipal LoggedInUser user, @PathVariable Long id, Model model) {
		BatchView batch = batchService.getForEdit(user.getShopId(), id);
		model.addAttribute("form", BatchForm.of(batch));
		return formPage(user, batch, model);
	}

	@PostMapping("/{id}")
	String update(@AuthenticationPrincipal LoggedInUser user, @PathVariable Long id,
			@Valid @ModelAttribute("form") BatchForm form, BindingResult errors, Model model,
			RedirectAttributes redirect) {
		// First, so another shop's batch gives 404 even when the form has mistakes.
		BatchView batch = batchService.getForEdit(user.getShopId(), id);
		checkYear(form, errors);
		if (!errors.hasErrors()) {
			try {
				batchService.update(user.getShopId(), id, form);
				redirect.addFlashAttribute("message", "Batch saved.");
				return "redirect:/batches";
			}
			catch (RuleBrokenException ex) {
				FormErrors.add(errors, ex);
			}
		}
		return formPage(user, batch, model);
	}

	/** Goes back to the page the button was on: the dashboard sends from=dashboard. */
	@PostMapping("/{id}/dispose")
	String dispose(@AuthenticationPrincipal LoggedInUser user, @PathVariable Long id,
			@RequestParam(defaultValue = "") String from, RedirectAttributes redirect) {
		try {
			batchService.dispose(user.getShopId(), id);
			redirect.addFlashAttribute("message", "Batch marked as disposed.");
		}
		catch (RuleBrokenException ex) {
			redirect.addFlashAttribute("error", ex.getMessage());
		}
		return from.equals("dashboard") ? "redirect:/dashboard" : "redirect:/batches";
	}

	/**
	 * Offers active suppliers, plus the batch's own supplier even if it is inactive.
	 * A batch with a claim offers only its own supplier.
	 */
	private String formPage(LoggedInUser user, BatchView batch, Model model) {
		Long currentSupplierId = batch == null ? null : batch.supplierId();
		boolean claimed = batch != null && batchService.hasClaim(user.getShopId(), batch.id());
		List<SupplierView> choices = supplierService.list(user.getShopId()).stream()
				.filter(supplier -> (supplier.active() && !claimed) || Objects.equals(supplier.id(), currentSupplierId))
				.toList();
		model.addAttribute("claimed", claimed);
		model.addAttribute("suppliers", choices);
		model.addAttribute("batch", batch);
		return "batches/form";
	}

	/** Catches typing mistakes such as the year 0202 or 20261. */
	private static void checkYear(BatchForm form, BindingResult errors) {
		LocalDate date = form.expiryDate();
		if (date != null && (date.getYear() < 2000 || date.getYear() > 2100)) {
			errors.rejectValue("expiryDate", "year", "Check the year of the expiry date");
		}
	}

}
