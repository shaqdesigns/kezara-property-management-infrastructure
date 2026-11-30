(function () {
  // Mobile navigation toggle
  var toggle = document.querySelector('.nav-toggle');
  var nav = document.getElementById('site-nav');
  if (toggle && nav) {
    toggle.addEventListener('click', function () {
      var open = nav.classList.toggle('open');
      toggle.setAttribute('aria-expanded', open ? 'true' : 'false');
    });
  }

  // Quote form: show only the services that belong to the chosen division
  var division = document.getElementById('division');
  var service = document.getElementById('serviceType');
  if (division && service) {
    var groups = Array.prototype.slice.call(service.querySelectorAll('optgroup'));
    var apply = function () {
      var want = division.value;
      groups.forEach(function (g) {
        var d = g.getAttribute('data-division');
        var show = !want || d === want;
        g.hidden = !show;
        g.disabled = !show;
      });
      var sel = service.options[service.selectedIndex];
      if (sel && sel.parentNode.tagName === 'OPTGROUP' && sel.parentNode.disabled) service.value = '';
    };
    division.addEventListener('change', apply);
    apply();
  }

  // Register PWA service worker for static shell assets
  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('/sw.js').catch(function () {});
  }
})();
