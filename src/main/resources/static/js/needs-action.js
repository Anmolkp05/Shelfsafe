// The "All / Can return / Cannot return / Expired" buttons above the dashboard's "Needs action" list.
// The whole list is already on the page, so this only hides and shows rows.
const filters = document.querySelector('.filters');

if (filters) {
	const buttons = [...filters.querySelectorAll('button')];
	const rows = [...document.querySelectorAll('.action-table tbody tr')];
	const count = document.querySelector('#action-count');
	filters.hidden = false;

	filters.addEventListener('click', event => {
		const chosen = event.target.closest('button');
		if (!chosen) {
			return;
		}
		buttons.forEach(button => button.setAttribute('aria-pressed', button === chosen));
		rows.forEach(row => row.hidden = chosen.dataset.kind !== '' && row.dataset.kind !== chosen.dataset.kind);
		const shown = rows.filter(row => !row.hidden).length;
		count.textContent = shown === 1 ? '1 batch' : shown + ' batches';
	});
}
