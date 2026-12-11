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
