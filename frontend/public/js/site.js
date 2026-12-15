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

  // Landlord rent collection form: toggle Business No + Account No (PAYBILL), Till No (TILL), or Phone No (PHONE)
  Array.prototype.slice.call(document.querySelectorAll('[data-rent-collection-form]')).forEach(function (box) {
    var methodSel = box.querySelector('[data-rc-method]');
    var numWrap = box.querySelector('[data-rc-number-wrap]');
    var numLabel = box.querySelector('[data-rc-number-label]');
    var numInput = box.querySelector('[data-rc-number-input]');
    var accWrap = box.querySelector('[data-rc-account-wrap]');
    var accInput = box.querySelector('[data-rc-account-input]');
    if (!methodSel || !numWrap || !numInput || !accWrap || !accInput) return;

    var sync = function () {
      var m = methodSel.value;
      if (!m) {
        numWrap.hidden = true;
        numInput.required = false;
        accWrap.hidden = true;
        accInput.required = false;
        return;
      }
      numWrap.hidden = false;
      numInput.required = true;
      if (m === 'PAYBILL') {
        if (numLabel) numLabel.textContent = 'Business No';
        numInput.placeholder = 'e.g. 522522';
        accWrap.hidden = false;
        accInput.required = true;
      } else if (m === 'TILL') {
        if (numLabel) numLabel.textContent = 'Till No';
        numInput.placeholder = 'e.g. 819200';
        accWrap.hidden = true;
        accInput.required = false;
        accInput.value = '';
      } else {
        if (numLabel) numLabel.textContent = 'M-Pesa Phone Number';
        numInput.placeholder = 'e.g. 0712345678';
        accWrap.hidden = true;
        accInput.required = false;
        accInput.value = '';
      }
    };

    methodSel.addEventListener('change', sync);
    sync();
  });

  // Register PWA service worker for static shell assets
  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('/sw.js').catch(function () {});
  }
})();
