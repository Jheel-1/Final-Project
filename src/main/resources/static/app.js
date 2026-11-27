// The hash keeps navigation working without a client-side framework.
function showPage() {
  const requested = location.hash.slice(1) || 'dashboard';
  const pages = [...document.querySelectorAll('.page')];
  const current = pages.some(page => page.id === requested) ? requested : 'dashboard';
  pages.forEach(page => { page.hidden = page.id !== current; });
  document.querySelectorAll('[data-page]').forEach(link => {
    if (link.dataset.page === current) link.setAttribute('aria-current', 'page');
    else link.removeAttribute('aria-current');
  });
}
window.addEventListener('hashchange', showPage);
showPage();
