// Small site behaviours: sliding pills, FAQ panels that grow open, and the number
// block counting up once when it scrolls into view. All respect reduced motion.
(function () {
  var still = window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)');

  // Sliding pill: an inverted copy of the labels, clipped to the chosen half (see style.css).
  function slider(pill) {
    var halves = Array.from(pill.children);
    var fill = document.createElement('span');
    fill.className = 'fill';
    fill.setAttribute('aria-hidden', 'true');
    fill.innerHTML = '<span class="edge right"><span class="undo"><span class="edge left"><span class="undo"><span class="row"></span></span></span></span></span>';
    halves.forEach(function (half) {
      half.querySelectorAll('i, .mark-copy').forEach(function (el, n) { el.style.setProperty('--i', n); });
      var copy = document.createElement('span');
      copy.className = half.className;
      copy.innerHTML = half.innerHTML;
      fill.querySelector('.row').append(copy);
    });
    pill.append(fill);
    pill.classList.add('sliding');
    function place() {
      var half = halves[pill.dataset.on];
      pill.style.setProperty('--l', half.offsetLeft - fill.offsetLeft + 'px');
      pill.style.setProperty('--r', half.offsetLeft + half.offsetWidth - fill.offsetLeft - fill.offsetWidth + 'px');
    }
    new ResizeObserver(place).observe(pill);
    place();
    return {
      halves: halves,
      to: function (n, instant) {
        if (Number(pill.dataset.on) === n) return;
        pill.classList.toggle('moved', !instant);
        pill.dataset.on = n;
        place();
      }
    };
  }

  // Install pill: the fill follows the pointer or the keyboard. A first tap shows the code, a second copies it.
  var install = document.querySelector('.install');
  if (install) {
    var choice = slider(install), ticked;
    choice.halves.forEach(function (half, n) {
      half.addEventListener('pointerenter', function (e) { if (e.pointerType === 'mouse') choice.to(n); });
      half.addEventListener('focus', function () { if (half.matches(':focus-visible')) choice.to(n); });
      half.addEventListener('click', function (e) {
        if (n === 1 && install.dataset.on !== '1') e.stopImmediatePropagation();
        else if (n === 1) {
          install.classList.add('copied');
          clearTimeout(ticked);
          ticked = setTimeout(function () { install.classList.remove('copied'); }, 1800);
        }
        choice.to(n);
      }, true);
    });
  }

  // Theme switch: follow the theme, without motion on the first paint.
  var toggle = document.querySelector('.toggle');
  if (toggle) {
    var theme = slider(toggle), first = true;
    document.addEventListener('themechange', function (e) {
      theme.to(e.detail === 'light' ? 1 : 0, first);
      first = false;
    });
  }

  // FAQ: measure the answer, then animate height and opacity into place. A new
  // click starts from the current height, so an interrupted panel never jumps.
  function grow(details, body, open) {
    var wasOpen = details.open;
    var from = body.getBoundingClientRect().height;
    if (!wasOpen) from = 0; // a closed panel reports its hidden layout height
    if (details._panel) details._panel.cancel();
    body.style.height = '';
    if (open) details.open = true;
    var to = open ? body.offsetHeight : 0;
    body.style.height = from + 'px';
    body.style.overflow = 'hidden';
    var panel = body.animate(
      [
        { height: from + 'px', opacity: open ? 0 : 1 },
        { height: to + 'px', opacity: open ? 1 : 0 }
      ],
      { duration: 260, easing: 'cubic-bezier(.2,.8,.2,1)' }
    );
    details._panel = panel;
    panel.finished.then(function () {
      if (details._panel !== panel) return;
      if (!open) details.open = false;
      body.style.height = '';
      body.style.overflow = '';
      details._panel = null;
    }, function () {});
  }

  document.querySelectorAll('details.more').forEach(function (details) {
    var body = details.querySelector('.more-body');
    var summary = details.querySelector('summary');
    if (!body || !summary || !body.animate) return;
    var open = details.open;
    summary.addEventListener('click', function (event) {
      if (still && still.matches) return;
      event.preventDefault();
      open = !open;
      grow(details, body, open);
    });
  });

  // Numbers: count to the value already in the markup, once, when seen.
  function roll(el, duration) {
    var end = Number(String(el.textContent).replace(/[^\d]/g, '')) || 0;
    var token = String(Date.now()) + Math.random();
    el.dataset.rolling = token;
    var start = performance.now();
    function step(now) {
      if (el.dataset.rolling !== token) return;
      var t = Math.min(1, (now - start) / duration);
      var value = end ? Math.round(end * (1 - Math.pow(1 - t, 3))) : Math.round(1 - t);
      el.textContent = value.toLocaleString('en-US');
      if (t < 1) requestAnimationFrame(step);
    }
    if (!end) el.textContent = '1';
    requestAnimationFrame(step);
  }

  var stats = document.querySelector('.stats');
  if (stats && window.IntersectionObserver) {
    var once = new IntersectionObserver(function (entries) {
      if (!entries[0].isIntersecting) return;
      once.disconnect();
      if (still && still.matches) return;
      stats.querySelectorAll('strong').forEach(function (el, i) {
        el.animate(
          [{ opacity: 0, transform: 'translateY(10px)' }, { opacity: 1, transform: 'none' }],
          { duration: 420, delay: i * 70, easing: 'cubic-bezier(.2,.8,.2,1)', fill: 'backwards' }
        );
        roll(el, 900);
      });
    }, { threshold: .4 });
    once.observe(stats);
  }
})();
