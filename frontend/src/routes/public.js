const express = require('express');
const api = require('../api');
const { ApiError } = require('../api');
const { services, options } = require('../content');

const router = express.Router();

const formOptions = { options, services };

/** Keeps only the listed keys and drops empty strings, so optional enums are never sent as "". */
function pick(body, keys) {
  const out = {};
  for (const key of keys) {
    const value = typeof body[key] === 'string' ? body[key].trim() : '';
    if (value !== '') out[key] = value;
  }
  return out;
}

function safeRef(ref) {
  return typeof ref === 'string' && /^[A-Z0-9-]{6,20}$/.test(ref) ? ref : '';
}

router.get('/', (req, res) => res.render('public/home', { title: 'Property management, maintenance and construction' }));

router.get('/services/:slug', (req, res, next) => {
  const service = services.find((s) => s.slug === req.params.slug);
  if (!service) return next();
  res.render('public/service', { title: service.title, service });
});

router.get('/about', (req, res) => res.render('public/about', { title: 'About us' }));
router.get('/contact', (req, res) => res.render('public/contact', { title: 'Contact us' }));
router.get('/privacy', (req, res) => res.render('public/privacy', { title: 'Privacy' }));

router.get('/house-hunting', async (req, res, next) => {
  const filters = {
    county: String(req.query.county || '').trim(),
    maxRent: String(req.query.maxRent || '').trim(),
    q: String(req.query.q || '').trim(),
  };
  try {
    const listings = await api.listings(filters, req.ip);
    res.render('public/house-hunting', { title: 'House Hunting', listings, filters });
  } catch (err) {
    next(err);
  }
});

router.get('/media/listings/:mediaId', async (req, res, next) => {
  if (!/^\d+$/.test(req.params.mediaId)) return res.status(404).end();
  try {
    await api.streamMedia(`/api/v1/public/listings/media/${req.params.mediaId}`, { ip: req.ip }, res);
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------- quote
router.get('/quote', (req, res) => {
  const division = options.divisions.some(([v]) => v === req.query.division) ? req.query.division : '';
  res.render('public/quote', { title: 'Get a quote', ...formOptions, form: { division }, errors: {}, formError: null });
});

router.post('/quote', async (req, res, next) => {
  const payload = {
    ...pick(req.body, [
      'fullName', 'email', 'phone', 'clientType', 'division', 'serviceType',
      'propertyType', 'location', 'budgetRange', 'message', 'website',
    ]),
    consent: req.body.consent === 'on',
  };
  try {
    const receipt = await api.createLead(payload, req.ip);
    return res.redirect(303, `/quote/sent?ref=${encodeURIComponent(receipt.reference)}`);
  } catch (err) {
    if (err instanceof ApiError && err.status === 400) {
      return res.status(400).render('public/quote', {
        title: 'Get a quote', ...formOptions, form: req.body, errors: err.fieldErrors || {}, formError: err.fieldErrors ? null : err.message,
      });
    }
    next(err);
  }
});

router.get('/quote/sent', (req, res) =>
  res.render('public/sent', {
    title: 'Quote request received',
    heading: 'Thank you. We have your quote request.',
    ref: safeRef(req.query.ref),
    detail: 'Our team will contact you on the number you gave. Keep this reference if you need to call us.',
    showTrack: false,
  })
);

// ---------------------------------------------------------------- repair request
router.get('/request', (req, res) =>
  res.render('public/request', { title: 'Report a repair', ...formOptions, form: {}, errors: {}, formError: null })
);

router.post('/request', async (req, res, next) => {
  const payload = {
    ...pick(req.body, [
      'requesterName', 'phone', 'email', 'requesterRole', 'propertyName', 'unitNumber',
      'location', 'category', 'urgency', 'description', 'website',
    ]),
    consent: req.body.consent === 'on',
  };
  try {
    const receipt = await api.createRequest(payload, req.ip);
    return res.redirect(303, `/request/sent?ref=${encodeURIComponent(receipt.reference)}`);
  } catch (err) {
    if (err instanceof ApiError && err.status === 400) {
      return res.status(400).render('public/request', {
        title: 'Report a repair', ...formOptions, form: req.body, errors: err.fieldErrors || {}, formError: err.fieldErrors ? null : err.message,
      });
    }
    next(err);
  }
});

router.get('/request/sent', (req, res) =>
  res.render('public/sent', {
    title: 'Request received',
    heading: 'Your repair request is in.',
    ref: safeRef(req.query.ref),
    detail: 'Keep this reference. You can check progress any time with it and the phone number you used.',
    showTrack: true,
  })
);

// ---------------------------------------------------------------- tracking
router.get('/track', (req, res) =>
  res.render('public/track', { title: 'Track a request', form: { reference: safeRef(req.query.ref) }, result: null, notFound: false })
);

router.post('/track', async (req, res, next) => {
  const reference = String(req.body.reference || '').trim().toUpperCase();
  const phone = String(req.body.phone || '').trim();
  try {
    const result = await api.track(reference, phone, req.ip);
    res.render('public/track', { title: 'Track a request', form: { reference, phone }, result, notFound: false });
  } catch (err) {
    if (err instanceof ApiError && (err.status === 404 || err.status === 400)) {
      return res.status(404).render('public/track', { title: 'Track a request', form: { reference, phone }, result: null, notFound: true });
    }
    next(err);
  }
});

module.exports = router;
