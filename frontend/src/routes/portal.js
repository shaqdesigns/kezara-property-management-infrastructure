const express = require('express');
const api = require('../api');
const { ApiError } = require('../api');
const config = require('../config');

const router = express.Router();

const PORTAL_COOKIE = 'kz_portal_token';
const cookieOptions = {
  httpOnly: true,
  sameSite: 'strict',
  secure: config.prod,
  path: '/portal',
  maxAge: 8 * 60 * 60 * 1000,
};

const MESSAGES = {
  passwordSet: 'Your password has been set. You can now sign in.',
  passwordChanged: 'Password updated.',
  tenantCreated: 'Tenant account created and set-password link issued.',
  inviteSent: 'A fresh 72-hour set-password link has been issued.',
  tenancyEnded: 'Tenancy ended and tenant access deactivated.',
  requestApproved: 'Request approved and sent to Kezara for action.',
  requestDeclined: 'Request declined.',
  rulesSaved: 'Property approval rules updated.',
  cleaningBooked: 'Cleaning booking submitted.',
  cleaningCancelled: 'Cleaning booking cancelled.',
  paymentSubmitted: 'Payment submitted for landlord confirmation.',
  paymentConfirmed: 'Payment confirmed and added to statement.',
  paymentRejected: 'Payment rejected.',
  listingConfirmed: 'Property confirmed and vacant units published for house hunting.',
  listingHidden: 'Property hidden from house hunting.',
  requestSent: 'Repair request submitted.',
};

const isId = (v) => /^\d+$/.test(String(v || ''));

const CATEGORIES = [
  'PLUMBING', 'ELECTRICAL', 'CARPENTRY', 'PAINTING', 'SECURITY',
  'CLEANING', 'LIFT_GENERATOR', 'STRUCTURAL', 'INSTALLATION',
  'APPLIANCE', 'PEST_CONTROL', 'ROOFING', 'GENERAL_REPAIR', 'OTHER',
];
const URGENCIES = ['ROUTINE', 'HIGH', 'EMERGENCY'];

// ---------------------------------------------------------------- public portal auth pages
router.get('/login', (req, res) => {
  res.render('portal/login', {
    title: 'Portal sign in',
    error: null,
    email: '',
    flash: MESSAGES[req.query.msg] || null,
  });
});

router.post('/login', async (req, res, next) => {
  const email = String(req.body.email || '').trim();
  const password = String(req.body.password || '');
  try {
    const result = await api.login(email, password, req.ip);
    if (result.role === 'ADMIN' || result.role === 'STAFF') {
      res.cookie('kz_token', result.token, {
        httpOnly: true, sameSite: 'strict', secure: config.prod, path: '/admin', maxAge: 8 * 60 * 60 * 1000,
      });
      return res.redirect(303, '/admin');
    }
    res.cookie(PORTAL_COOKIE, result.token, cookieOptions);
    res.redirect(303, result.role === 'LANDLORD' ? '/portal/landlord' : '/portal/tenant');
  } catch (err) {
    if (err instanceof ApiError && [400, 401, 429].includes(err.status)) {
      const error = err.status === 429
        ? 'Too many attempts. Please wait a while and try again.'
        : err.message || 'Incorrect email or password.';
      return res.status(err.status === 429 ? 429 : 401).render('portal/login', {
        title: 'Portal sign in', error, email, flash: null,
      });
    }
    next(err);
  }
});

router.post('/logout', (req, res) => {
  res.clearCookie(PORTAL_COOKIE, { path: '/portal', httpOnly: true, sameSite: 'strict', secure: config.prod });
  res.set('Cache-Control', 'no-store, no-cache, must-revalidate, private');
  res.redirect(303, '/portal/login');
});

router.get('/set-password', (req, res) => {
  res.render('portal/set-password', {
    title: 'Set your password',
    token: String(req.query.token || ''),
    error: null,
  });
});

router.post('/set-password', async (req, res, next) => {
  const token = String(req.body.token || '').trim();
  const newPassword = String(req.body.newPassword || '');
  const consent = req.body.consent === 'on';
  try {
    await api.setPassword({ token, newPassword, consent }, req.ip);
    res.redirect(303, '/portal/login?msg=passwordSet');
  } catch (err) {
    if (err instanceof ApiError && [400, 403, 429].includes(err.status)) {
      return res.status(err.status).render('portal/set-password', {
        title: 'Set your password', token, error: err.message,
      });
    }
    next(err);
  }
});

router.get('/forgot-password', (req, res) => {
  res.render('portal/forgot-password', {
    title: 'Forgot password',
    sent: false,
    error: null,
  });
});

router.post('/forgot-password', async (req, res, next) => {
  const email = String(req.body.email || '').trim();
  try {
    await api.forgotPassword(email, req.ip);
    res.render('portal/forgot-password', { title: 'Forgot password', sent: true, error: null });
  } catch (err) {
    if (err instanceof ApiError && [400, 429].includes(err.status)) {
      return res.status(err.status).render('portal/forgot-password', {
        title: 'Forgot password', sent: false, error: err.message,
      });
    }
    next(err);
  }
});

// ---------------------------------------------------------------- authenticated portal area
router.use(async (req, res, next) => {
  res.set('Cache-Control', 'no-store, no-cache, must-revalidate, private');
  res.set('Pragma', 'no-cache');
  res.set('Expires', '0');
  const token = req.cookies[PORTAL_COOKIE];
  if (!token) return res.redirect('/portal/login');
  try {
    req.token = token;
    req.user = await api.me(token);
    res.locals.user = req.user;
    res.locals.flash = MESSAGES[req.query.msg] || null;
    next();
  } catch (err) {
    next(err);
  }
});


router.get('/', (req, res) => {
  if (req.user.role === 'LANDLORD') return res.redirect('/portal/landlord');
  if (req.user.role === 'TENANT') return res.redirect('/portal/tenant');
  return res.redirect('/admin');
});

router.post('/change-password', async (req, res, next) => {
  const target = req.user.role === 'LANDLORD' ? '/portal/landlord' : '/portal/tenant';
  try {
    await api.changePassword(req.token, {
      currentPassword: String(req.body.currentPassword || ''),
      newPassword: String(req.body.newPassword || ''),
    });
    res.redirect(303, `${target}?msg=passwordChanged`);
  } catch (err) {
    if (err instanceof ApiError && err.status === 400) {
      return res.redirect(303, `${target}?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

// ---------------------------------------------------------------- landlord portal
async function loadLandlordData(token) {
  const [properties, tenants, requests, payments, statements, projects, rentCollection] = await Promise.all([
    api.landlordProperties(token),
    api.landlordTenants(token),
    api.landlordRequests(token),
    api.landlordPayments(token).catch(() => []),
    api.landlordStatements(token).catch(() => []),
    api.landlordProjects(token).catch(() => []),
    api.landlordGetRentCollection(token).catch(() => ({ paybillOrTill: null, accountFormat: null })),
  ]);
  const [unitLists, rules, mediaLists] = await Promise.all([
    Promise.all(properties.map((p) => api.landlordUnits(token, p.id))),
    Promise.all(properties.map((p) => api.landlordGetRule(token, p.id).catch(() => null))),
    Promise.all(properties.map((p) => api.landlordPropertyMedia(token, p.id).catch(() => []))),
  ]);
  const units = unitLists.flat();
  const mediaByProperty = {};
  properties.forEach((p, idx) => { mediaByProperty[p.id] = mediaLists[idx] || []; });
  return { properties, units, tenants, requests, payments, statements, projects, rentCollection, mediaByProperty, rules: rules.filter(Boolean) };
}

router.get('/landlord', async (req, res, next) => {
  if (req.user.role !== 'LANDLORD') return res.redirect('/portal');
  try {
    const data = await loadLandlordData(req.token);
    res.render('portal/landlord', {
      title: 'Landlord portal',
      ...data,
      inviteToken: req.query.invite || null,
      formError: req.query.err || null,
    });
  } catch (err) {
    next(err);
  }
});


router.post('/landlord/tenants', async (req, res, next) => {
  if (req.user.role !== 'LANDLORD') return res.status(403).render('error', { title: 'Forbidden', code: 403, message: 'Landlords only.' });
  const body = {
    unitId: Number(req.body.unitId),
    fullName: String(req.body.fullName || '').trim(),
    email: String(req.body.email || '').trim() || null,
    phone: String(req.body.phone || '').trim(),
    startDate: String(req.body.startDate || '').trim(),
  };
  try {
    const created = await api.landlordCreateTenant(req.token, body);
    const invite = created.inviteToken ? `&invite=${encodeURIComponent(created.inviteToken)}` : '';
    res.redirect(303, `/portal/landlord?msg=tenantCreated${invite}`);
  } catch (err) {
    if (err instanceof ApiError && [400, 404, 409].includes(err.status)) {
      const data = await loadLandlordData(req.token).catch(() => ({ properties: [], units: [], tenants: [], requests: [] }));
      return res.status(err.status).render('portal/landlord', {
        title: 'Landlord portal', ...data, inviteToken: null, formError: err.message,
      });
    }
    next(err);
  }
});

router.post('/landlord/tenants/:tenancyId/resend-invite', async (req, res, next) => {
  if (req.user.role !== 'LANDLORD') return res.status(403).render('error', { title: 'Forbidden', code: 403, message: 'Landlords only.' });
  if (!isId(req.params.tenancyId)) return res.redirect('/portal/landlord');
  try {
    const updated = await api.landlordResendInvite(req.token, req.params.tenancyId);
    const invite = updated.inviteToken ? `&invite=${encodeURIComponent(updated.inviteToken)}` : '';
    res.redirect(303, `/portal/landlord?msg=inviteSent${invite}`);
  } catch (err) {
    next(err);
  }
});


router.post('/landlord/tenancies/:tenancyId/end', async (req, res, next) => {
  if (req.user.role !== 'LANDLORD') return res.status(403).render('error', { title: 'Forbidden', code: 403, message: 'Landlords only.' });
  if (!isId(req.params.tenancyId)) return res.redirect('/portal/landlord');
  try {
    await api.landlordEndTenancy(req.token, req.params.tenancyId);
    res.redirect(303, '/portal/landlord?msg=tenancyEnded');
  } catch (err) {
    next(err);
  }
});


router.post('/landlord/requests/:id/approve', async (req, res, next) => {
  if (req.user.role !== 'LANDLORD') return res.status(403).render('error', { title: 'Forbidden', code: 403, message: 'Landlords only.' });
  if (!isId(req.params.id)) return res.redirect('/portal/landlord');
  const limitRaw = String(req.body.approvalLimit || '').trim();
  try {
    await api.landlordApproveRequest(req.token, req.params.id, {
      approvalLimit: limitRaw ? Number(limitRaw) : null,
      costBearer: req.body.costBearer || 'LANDLORD',
      note: String(req.body.note || '').trim() || null,
    });
    res.redirect(303, '/portal/landlord?msg=requestApproved');
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      return res.redirect(303, `/portal/landlord?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

router.post('/landlord/requests/:id/decline', async (req, res, next) => {
  if (req.user.role !== 'LANDLORD') return res.status(403).render('error', { title: 'Forbidden', code: 403, message: 'Landlords only.' });
  if (!isId(req.params.id)) return res.redirect('/portal/landlord');
  try {
    await api.landlordDeclineRequest(req.token, req.params.id, String(req.body.reason || '').trim());
    res.redirect(303, '/portal/landlord?msg=requestDeclined');
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      return res.redirect(303, `/portal/landlord?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

router.post('/landlord/properties/:propertyId/rules', async (req, res, next) => {
  if (req.user.role !== 'LANDLORD') return res.status(403).render('error', { title: 'Forbidden', code: 403, message: 'Landlords only.' });
  if (!isId(req.params.propertyId)) return res.redirect('/portal/landlord');
  const limitRaw = String(req.body.autoApproveLimit || '').trim();
  try {
    await api.landlordUpdateRule(req.token, req.params.propertyId, {
      autoApproveLimit: limitRaw ? Number(limitRaw) : null,
      emergencyPreapproved: req.body.emergencyPreapproved === 'on',
      cleaningPayer: req.body.cleaningPayer === 'LANDLORD' ? 'LANDLORD' : 'TENANT',
    });
    res.redirect(303, '/portal/landlord?msg=rulesSaved');
  } catch (err) {
    if (err instanceof ApiError && err.status === 400) {
      return res.redirect(303, `/portal/landlord?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

router.post('/landlord/payments/:id/confirm', async (req, res, next) => {
  if (req.user.role !== 'LANDLORD') return res.status(403).render('error', { title: 'Forbidden', code: 403, message: 'Landlords only.' });
  if (!isId(req.params.id)) return res.redirect('/portal/landlord');
  try {
    await api.landlordConfirmPayment(req.token, req.params.id);
    res.redirect(303, '/portal/landlord?msg=paymentConfirmed');
  } catch (err) {
    if (err instanceof ApiError && [404, 409].includes(err.status)) {
      return res.redirect(303, `/portal/landlord?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

router.post('/landlord/payments/:id/reject', async (req, res, next) => {
  if (req.user.role !== 'LANDLORD') return res.status(403).render('error', { title: 'Forbidden', code: 403, message: 'Landlords only.' });
  if (!isId(req.params.id)) return res.redirect('/portal/landlord');
  try {
    await api.landlordRejectPayment(req.token, req.params.id, String(req.body.reason || '').trim());
    res.redirect(303, '/portal/landlord?msg=paymentRejected');
  } catch (err) {
    if (err instanceof ApiError && [400, 404, 409].includes(err.status)) {
      return res.redirect(303, `/portal/landlord?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

router.get('/landlord/projects/:id', async (req, res, next) => {
  if (req.user.role !== 'LANDLORD') return res.redirect('/portal');
  if (!isId(req.params.id)) return res.redirect('/portal/landlord');
  try {
    const detail = await api.landlordProjectDetail(req.token, req.params.id);
    res.render('portal/project', { title: detail.project.name, detail });
  } catch (err) {
    if (err instanceof ApiError && err.status === 404) {
      return res.status(404).render('error', { title: 'Not found', code: 404, message: 'Project not found.' });
    }
    next(err);
  }
});

router.post('/landlord/properties/:propertyId/confirm-listing', async (req, res, next) => {
  if (req.user.role !== 'LANDLORD') return res.status(403).render('error', { title: 'Forbidden', code: 403, message: 'Landlords only.' });
  if (!isId(req.params.propertyId)) return res.redirect('/portal/landlord');
  const confirmed = req.body.confirmed !== 'false';
  try {
    await api.landlordConfirmListing(req.token, req.params.propertyId, confirmed);
    res.redirect(303, `/portal/landlord?msg=${confirmed ? 'listingConfirmed' : 'listingHidden'}`);
  } catch (err) {
    next(err);
  }
});

router.post('/landlord/rent-collection', async (req, res, next) => {
  if (req.user.role !== 'LANDLORD') return res.status(403).render('error', { title: 'Forbidden', code: 403, message: 'Landlords only.' });
  try {
    await api.landlordSaveRentCollection(req.token, {
      rentCollectionMethod: String(req.body.rentCollectionMethod || '').trim() || null,
      paybillOrTill: String(req.body.paybillOrTill || '').trim(),
      accountFormat: String(req.body.accountFormat || '').trim() || null,
    });
    res.redirect(303, '/portal/landlord?msg=saved');
  } catch (err) {
    if (err instanceof ApiError && [400, 404].includes(err.status)) {
      const detail = err.fieldErrors
        ? Object.entries(err.fieldErrors).map(([k, v]) => `${k}: ${v}`).join(', ')
        : '';
      const msg = detail ? `${err.message} (${detail})` : err.message;
      return res.redirect(303, `/portal/landlord?err=${encodeURIComponent(msg)}`);
    }
    next(err);
  }
});


router.get('/landlord/properties/:propertyId/media/:mediaId', async (req, res, next) => {
  if (req.user.role !== 'LANDLORD') return res.status(403).end();
  if (!isId(req.params.propertyId) || !isId(req.params.mediaId)) return res.status(404).end();
  try {
    await api.streamMedia(`/api/v1/landlord/properties/${req.params.propertyId}/media/${req.params.mediaId}`, { token: req.token }, res);
  } catch (err) {
    next(err);
  }
});


// ---------------------------------------------------------------- tenant portal
router.get('/tenant', async (req, res, next) => {
  if (req.user.role !== 'TENANT') return res.redirect('/portal');
  try {
    const [unit, requests, cleaningCatalog, cleaningBookings, rent] = await Promise.all([
      api.tenantUnit(req.token),
      api.tenantRequests(req.token),
      api.tenantCleaningCatalog(req.token).catch(() => []),
      api.tenantCleaningBookings(req.token).catch(() => []),
      api.tenantRent(req.token).catch(() => null),
    ]);
    res.render('portal/tenant', {
      title: 'Tenant portal',
      unit,
      requests,
      cleaningCatalog,
      cleaningBookings,
      rent,
      categories: CATEGORIES,
      urgencies: URGENCIES,
      formError: req.query.err || null,
    });
  } catch (err) {
    next(err);
  }
});


router.post('/tenant/rent/payments', async (req, res, next) => {
  if (req.user.role !== 'TENANT') return res.status(403).render('error', { title: 'Forbidden', code: 403, message: 'Tenants only.' });
  try {
    await api.tenantSubmitPayment(req.token, {
      rentChargeId: req.body.rentChargeId ? Number(req.body.rentChargeId) : null,
      mpesaCode: String(req.body.mpesaCode || '').trim(),
      amount: Number(req.body.amount || 0),
      paidDate: String(req.body.paidDate || '').trim(),
      notes: String(req.body.notes || '').trim() || null,
    });
    res.redirect(303, '/portal/tenant?msg=paymentSubmitted');
  } catch (err) {
    if (err instanceof ApiError && [400, 403, 404, 409].includes(err.status)) {
      return res.redirect(303, `/portal/tenant?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

router.post('/tenant/cleaning', async (req, res, next) => {
  if (req.user.role !== 'TENANT') return res.status(403).render('error', { title: 'Forbidden', code: 403, message: 'Tenants only.' });
  try {
    await api.tenantBookCleaning(req.token, {
      serviceId: Number(req.body.serviceId),
      scheduledDate: String(req.body.scheduledDate || '').trim(),
      timeSlot: String(req.body.timeSlot || 'MORNING'),
      recurrence: String(req.body.recurrence || 'ONE_TIME'),
      paymentRef: String(req.body.paymentRef || '').trim() || null,
      notes: String(req.body.notes || '').trim() || null,
    });
    res.redirect(303, '/portal/tenant?msg=cleaningBooked');
  } catch (err) {
    if (err instanceof ApiError && [400, 403, 404].includes(err.status)) {
      return res.redirect(303, `/portal/tenant?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

router.post('/tenant/cleaning/:id/cancel', async (req, res, next) => {
  if (req.user.role !== 'TENANT') return res.status(403).render('error', { title: 'Forbidden', code: 403, message: 'Tenants only.' });
  if (!isId(req.params.id)) return res.redirect('/portal/tenant');
  try {
    await api.tenantCancelCleaning(req.token, req.params.id);
    res.redirect(303, '/portal/tenant?msg=cleaningCancelled');
  } catch (err) {
    if (err instanceof ApiError && err.status === 409) {
      return res.redirect(303, `/portal/tenant?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

router.post('/tenant/requests', async (req, res, next) => {
  if (req.user.role !== 'TENANT') return res.status(403).render('error', { title: 'Forbidden', code: 403, message: 'Tenants only.' });
  const body = {
    category: String(req.body.category || ''),
    subType: String(req.body.subType || '').trim() || null,
    urgency: String(req.body.urgency || ''),
    description: String(req.body.description || '').trim(),
  };
  try {
    await api.tenantCreateRequest(req.token, body);
    res.redirect(303, '/portal/tenant?msg=requestSent');
  } catch (err) {
    if (err instanceof ApiError && [400, 403].includes(err.status)) {
      const [unit, requests] = await Promise.all([
        api.tenantUnit(req.token).catch(() => null),
        api.tenantRequests(req.token).catch(() => []),
      ]);
      return res.status(err.status).render('portal/tenant', {
        title: 'Tenant portal',
        unit,
        requests,
        categories: CATEGORIES,
        urgencies: URGENCIES,
        formError: err.message,
      });
    }
    next(err);
  }
});

module.exports = router;
