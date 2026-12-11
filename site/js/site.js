{
	const links = [...document.querySelectorAll('a.zoom')];
	const box = document.getElementById('box');
	const img = document.getElementById('box-img');
	let at = 0;

	const show = (i) => {
		at = (i + links.length) % links.length;
		const link = links[at];
		const { href } = link;
		const { alt } = link.querySelector('img');
		// The figure's own caption reads better than alt text; the alt stays for screen readers.
		const cap = link.closest('figure')?.querySelector('figcaption');
		const parts = cap ? [...cap.children].map(({ textContent }) => textContent) : [];
		img.src = href;
		img.alt = alt;
		document.getElementById('box-cap').textContent = parts.join(' · ') || cap?.textContent || alt;
		document.getElementById('box-n').textContent = `${at + 1} of ${links.length}`;
	};

	links.forEach((a, i) => a.addEventListener('click', (e) => {
		if (!box.showModal) return;
		e.preventDefault();
		show(i);
		box.showModal();
	}));

	document.getElementById('box-prev').onclick = () => show(at - 1);
	document.getElementById('box-next').onclick = () => show(at + 1);
	document.getElementById('box-close').onclick = () => box.close();
	box.addEventListener('click', (e) => {
		const { target } = e;
		if (target === box || target.tagName === 'FIGURE') box.close();
	});
	box.addEventListener('keydown', (e) => {
		const { key } = e;
		if (key === 'ArrowLeft') show(at - 1);
		if (key === 'ArrowRight') show(at + 1);
	});
}

{
	const shot = document.getElementById('hero-shot');
	const modes = [...document.querySelectorAll('.modes button')];
	let touched = false;

	const pick = (button) => {
		const { src, alt, cap, mode } = button.dataset;
		modes.forEach((b) => b.setAttribute('aria-pressed', b === button));
		shot.closest('.shotwrap').classList.toggle('pad', mode === 'pad');
		shot.href = src;
		Object.assign(shot.querySelector('img'), { src, alt });
		document.getElementById('hero-cap').textContent = cap;
	};

	modes.forEach((button) => button.addEventListener('click', () => { touched = true; pick(button); }));

	// One look at the controller on first load, then back to touch; a click or reduced motion cancels it.
	const [phone, pad] = modes;
	if (pad && !matchMedia('(prefers-reduced-motion: reduce)').matches) {
		const preload = new Image();
		preload.onload = () => {
			setTimeout(() => touched || pick(pad), 1200);
			setTimeout(() => touched || pick(phone), 3800);
		};
		preload.src = pad.dataset.src;
	}
}
