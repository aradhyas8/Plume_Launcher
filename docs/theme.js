// Light or dark site theme. Follows the device until the visitor picks one
// with the Dark/Light switch under the home screenshot.
(function () {
  var root = document.documentElement;
  var media = window.matchMedia ? matchMedia('(prefers-color-scheme: light)') : null;
  var saved = null;
  try { saved = localStorage.getItem('theme'); } catch (e) {}
  if (saved === 'light' || saved === 'dark') root.dataset.theme = saved;

  function current() {
    return root.dataset.theme || (media && media.matches ? 'light' : 'dark');
  }
  function announce() {
    document.dispatchEvent(new CustomEvent('themechange', { detail: current() }));
  }
  window.plumeTheme = current;
  window.plumeSetTheme = function (theme) {
    root.dataset.theme = theme;
    try { localStorage.setItem('theme', theme); } catch (e) {}
    announce();
  };

  if (media && media.addEventListener) media.addEventListener('change', function () { if (!root.dataset.theme) announce(); });
  document.addEventListener('DOMContentLoaded', announce);

  // Animate the FAQ and install accordions. The summary stays the native control.
  document.addEventListener('DOMContentLoaded', function () {
    var reduce = matchMedia('(prefers-reduced-motion: reduce)');
    document.querySelectorAll('.more').forEach(function (details) {
      var summary = details.querySelector('summary');
      var body = details.querySelector('.more-body');
      if (!summary || !body) return;
      var state = details.open ? 'open' : 'closed';
      var anim = null;
      var token = 0;
      summary.addEventListener('click', function (event) {
        event.preventDefault();
        if (reduce.matches) {
          if (anim) { anim.cancel(); anim = null; }
          details.classList.remove('is-closing');
          details.open = state !== 'open';
          state = details.open ? 'open' : 'closed';
          body.style.height = '';
          body.style.opacity = '';
          return;
        }
        var wasOpen = state === 'open';
        state = wasOpen ? 'closed' : 'open';
        if (!body.animate) {
          details.open = state === 'open';
          details.classList.remove('is-closing');
          return;
        }
        if (state === 'open') {
          details.open = true;
          details.classList.remove('is-closing');
        } else {
          details.classList.add('is-closing');
        }
        var hadAnim = !!anim;
        var start = body.getBoundingClientRect().height;
        var startOpacity = parseFloat(getComputedStyle(body).opacity);
        if (state === 'open' && !wasOpen && !hadAnim) {
          start = 0;
          startOpacity = 0;
        }
        var target = state === 'open' ? body.scrollHeight : 0;
        var mine = ++token;
        if (anim) anim.cancel();
        body.style.height = start + 'px';
        body.style.opacity = startOpacity;
        anim = body.animate(
          [{ height: start + 'px', opacity: startOpacity }, { height: target + 'px', opacity: state === 'open' ? 1 : 0 }],
          { duration: state === 'open' ? 260 : 180, easing: 'cubic-bezier(.2,.8,.2,1)' }
        );
        anim.onfinish = function () {
          if (mine !== token) return;
          anim = null;
          body.style.height = '';
          body.style.opacity = '';
          if (state === 'closed') {
            details.open = false;
            details.classList.remove('is-closing');
          }
        };
      });
      details.addEventListener('toggle', function () {
        if (!anim) state = details.open ? 'open' : 'closed';
      });
    });
  });
})();
