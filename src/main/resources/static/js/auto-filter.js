// Submits a filter form as soon as one of its dropdowns changes.
// To use it on a page, add data-auto-filter to the form and include this script.
document.querySelectorAll('form[data-auto-filter]').forEach(form => {

	// Only dropdowns do this. Typing in a text box never submits; pressing Enter does.
	form.addEventListener('change', event => {
		if (event.target.matches('select')) {
			form.requestSubmit();
		}
	});

	// After the Back button, make the dropdowns match the list on the page again.
	window.addEventListener('pageshow', event => {
		if (event.persisted) {
			form.reset();
		}
	});
});
