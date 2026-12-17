// Counts down on the login page after too many wrong attempts. This only shows the time. The server decides when
// the wait is over, and sends the time left again whenever the page opens.
// It is in this folder because visitors can load it before they log in.
const wait = document.querySelector('#login-wait');

if (wait) {
	const timer = wait.querySelector('[role=timer]');
	const ready = document.querySelector('#login-ready');
	const email = document.querySelector('#email');
	const button = document.querySelector('#login-button');
	// Compared with the clock on every tick, because browsers slow timers down in background tabs.
	const end = Date.now() + wait.dataset.seconds * 1000;

	// Screen readers read the wait with the email box once. Later that time would be wrong, so take it away.
	const stopReading = () => email.removeAttribute('aria-describedby');

	const tick = () => {
		const left = Math.ceil((end - Date.now()) / 1000);
		if (left > 0) {
			const text = Math.floor(left / 60) + ':' + String(left % 60).padStart(2, '0');
			if (timer.textContent !== text) {
				timer.textContent = text;
			}
			return;
		}
		clearInterval(ticking);
		stopReading();
		wait.remove();
		button.disabled = false;
		ready.textContent = 'You can try again now.';
	};

	button.disabled = true;
	email.addEventListener('blur', stopReading, { once: true });
	const ticking = setInterval(tick, 250);
}
