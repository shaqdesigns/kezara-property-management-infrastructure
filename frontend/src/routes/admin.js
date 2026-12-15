const express = require('express');
const api = require('../api');
const { ApiError } = require('../api');
const config = require('../config');

const router = express.Router();

const TOKEN_COOKIE = 'kz_token';
const cookieOptions = {
  httpOnly: true,
  sameSite: 'strict',
  secure: config.prod,
  path: '/admin',
  maxAge: 8 * 60 * 60 * 1000,
};

const MESSAGES = {
  status: 'Status updated.',
  assigned: 'Assignment saved.',
  quoted: 'Quote saved.',
  scheduled: 'Job scheduled.',
  completed: 'Job marked complete.',
  vendorCreated: 'Vendor added.',
  vendorToggled: 'Vendor status updated.',
  cleaningCreated: 'Cleaning package added.',
  cleaningUpdatedPrice: 'Cleaning package updated.',
  cleaningToggled: 'Cleaning package updated.',
  cleaningUpdated: 'Cleaning booking updated.',
  created: 'Staff account created.',
  clientCreated: 'Owner client created.',
  clientTerminated: 'Client terminated and logins deactivated.',
  inviteSent: 'Fresh 72-hour set-password link issued.',
  propertyCreated: 'Property added.',
  unitCreated: 'Unit added.',
  unitsImported: 'Units imported.',
  tenancyCreated: 'Tenant onboarded and invite issued.',
  tenancyEnded: 'Tenancy ended.',
  billingSaved: 'Property billing & fee settings saved.',
  chargesGenerated: 'Monthly rent charges generated.',
  statementGenerated: 'Monthly landlord statement and fee invoice generated.',
  invoicePaid: 'Fee invoice marked as paid.',
  projectCreated: 'Construction project created.',
  projectUpdated: 'Project updated.',
  stageAdded: 'Milestone stage added.',
  budgetAdded: 'Budget line added.',
  siteUpdateAdded: 'Site update posted.',
  subcontractorAdded: 'Subcontractor added.',
  certIssued: 'Payment certificate issued.',
  certPaid: 'Payment certificate marked paid.',
  mediaUploaded: 'Property photo/video uploaded.',
  mediaDeleted: 'Media removed.',
  listingToggled: 'Unit house-hunting visibility updated.',
  locationSaved: 'Property map pin updated.',
};

const isId = (value) => /^\d+$/.test(value);
const intParam = (value, fallback) => (/^\d+$/.test(String(value || '')) ? Number(value) : fallback);

/** Query-string builder for filter links and pagination. */
function qs(params) {
  const p = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== null && v !== '') p.set(k, v);
  }
  const s = p.toString();
  return s ? `?${s}` : '';
}

// ---------------------------------------------------------------- sign in / out (no auth wall)
router.get('/login', (req, res) => {
  if (req.cookies[TOKEN_COOKIE]) return res.redirect('/admin');
  res.render('admin/login', { title: 'Staff sign in', error: null, email: '' });
});

router.post('/login', async (req, res, next) => {
  const email = String(req.body.email || '').trim();
  const password = String(req.body.password || '');
  try {
    const result = await api.login(email, password, req.ip);
    res.cookie(TOKEN_COOKIE, result.token, cookieOptions);
    res.redirect(303, '/admin');
  } catch (err) {
    if (err instanceof ApiError && [400, 401, 429].includes(err.status)) {
      const error =
        err.status === 429 ? 'Too many attempts. Please wait a while and try again.' : 'Incorrect email or password.';
      return res.status(err.status === 429 ? 429 : 401).render('admin/login', { title: 'Staff sign in', error, email });
    }
    next(err);
  }
});

router.post('/logout', (req, res) => {
  res.clearCookie(TOKEN_COOKIE, { path: '/admin', httpOnly: true, sameSite: 'strict', secure: config.prod });
  res.set('Cache-Control', 'no-store, no-cache, must-revalidate, private');
  res.redirect(303, '/admin/login');
});

// ---------------------------------------------------------------- everything below needs a valid token
router.use(async (req, res, next) => {
  res.set('Cache-Control', 'no-store, no-cache, must-revalidate, private');
  res.set('Pragma', 'no-cache');
  res.set('Expires', '0');
  const token = req.cookies[TOKEN_COOKIE];
  if (!token) return res.redirect('/admin/login');
  try {
    req.token = token;
    req.user = await api.me(token); // also catches expired tokens and deactivated accounts
    if (!['ADMIN', 'STAFF'].includes(req.user.role)) {
      res.clearCookie(TOKEN_COOKIE, { path: '/admin' });
      return res.redirect('/portal/login');
    }
    res.locals.user = req.user;
    res.locals.flash = MESSAGES[req.query.msg] || null;
    res.locals.qs = qs;
    next();
  } catch (err) {
    next(err); // 401 is turned into "clear cookie and go to login" by the global error handler
  }
});

router.get('/', async (req, res, next) => {
  try {
    const summary = await api.summary(req.token);
    res.render('admin/dashboard', { title: 'Dashboard', summary });
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------- leads
router.get('/leads', async (req, res, next) => {
  const filters = {
    status: req.query.status || '',
    division: req.query.division || '',
    q: String(req.query.q || '').slice(0, 100),
  };
  const page = intParam(req.query.page, 0);
  try {
    const data = await api.leads(req.token, { ...filters, page, size: 20 });
    res.render('admin/leads', { title: 'Quote requests', data, filters });
  } catch (err) {
    if (err instanceof ApiError && err.status === 400) return res.redirect('/admin/leads');
    next(err);
  }
});

async function renderLead(req, res, id, error) {
  const [detail, staff] = await Promise.all([api.lead(req.token, id), api.users(req.token)]);
  res.status(error ? 409 : 200).render('admin/lead', { title: detail.lead.reference, detail, staff, error: error || null });
}

router.get('/leads/:id', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await renderLead(req, res, req.params.id);
  } catch (err) {
    if (err instanceof ApiError && err.status === 404) return next();
    next(err);
  }
});

router.post('/leads/:id/status', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.setLeadStatus(req.token, req.params.id, { status: req.body.status, note: String(req.body.note || '').trim() || undefined });
    res.redirect(303, `/admin/leads/${req.params.id}?msg=status`);
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      return renderLead(req, res, req.params.id, err.message).catch(next);
    }
    next(err);
  }
});

router.post('/leads/:id/assign', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.assignLead(req.token, req.params.id, req.body.userId ? Number(req.body.userId) : null);
    res.redirect(303, `/admin/leads/${req.params.id}?msg=assigned`);
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      return renderLead(req, res, req.params.id, err.message).catch(next);
    }
    next(err);
  }
});

// ---------------------------------------------------------------- service requests
router.get('/requests', async (req, res, next) => {
  const filters = {
    status: req.query.status || '',
    urgency: req.query.urgency || '',
    category: req.query.category || '',
    q: String(req.query.q || '').slice(0, 100),
  };
  const page = intParam(req.query.page, 0);
  try {
    const data = await api.requests(req.token, { ...filters, page, size: 20 });
    res.render('admin/requests', { title: 'Service requests', data, filters });
  } catch (err) {
    if (err instanceof ApiError && err.status === 400) return res.redirect('/admin/requests');
    next(err);
  }
});

async function renderRequest(req, res, id, error) {
  const detail = await api.request(req.token, id);
  const [staff, vendors] = await Promise.all([
    api.users(req.token),
    api.vendors(req.token, true, detail.request.category).catch(() => []),
  ]);
  res.status(error ? 409 : 200).render('admin/request', {
    title: detail.request.reference, detail, staff, vendors, error: error || null,
  });
}

router.get('/requests/:id', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await renderRequest(req, res, req.params.id);
  } catch (err) {
    if (err instanceof ApiError && err.status === 404) return next();
    next(err);
  }
});

router.post('/requests/:id/status', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.setRequestStatus(req.token, req.params.id, { status: req.body.status, note: String(req.body.note || '').trim() || undefined });
    res.redirect(303, `/admin/requests/${req.params.id}?msg=status`);
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      return renderRequest(req, res, req.params.id, err.message).catch(next);
    }
    next(err);
  }
});


router.post('/requests/:id/assign', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.assignRequest(req.token, req.params.id, req.body.userId ? Number(req.body.userId) : null);
    res.redirect(303, `/admin/requests/${req.params.id}?msg=assigned`);
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      return renderRequest(req, res, req.params.id, err.message).catch(next);
    }
    next(err);
  }
});


router.post('/requests/:id/quote', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.quoteRequest(req.token, req.params.id, {
      quotedAmount: Number(req.body.quotedAmount),
      costBearer: req.body.costBearer || undefined,
      note: String(req.body.note || '').trim() || undefined,
    });
    res.redirect(303, `/admin/requests/${req.params.id}?msg=quoted`);
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      return renderRequest(req, res, req.params.id, err.message).catch(next);
    }
    next(err);
  }
});


router.post('/requests/:id/schedule', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  const rawDate = String(req.body.scheduledAt || '').trim();
  const isoDate = rawDate ? new Date(rawDate).toISOString() : '';
  try {
    await api.scheduleRequest(req.token, req.params.id, {
      vendorId: req.body.vendorId ? Number(req.body.vendorId) : null,
      scheduledAt: isoDate,
      note: String(req.body.note || '').trim() || undefined,
    });
    res.redirect(303, `/admin/requests/${req.params.id}?msg=scheduled`);
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      return renderRequest(req, res, req.params.id, err.message).catch(next);
    }
    next(err);
  }
});


router.post('/requests/:id/complete', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  const costRaw = String(req.body.finalCost || '').trim();
  try {
    await api.completeRequest(req.token, req.params.id, {
      finalCost: costRaw ? Number(costRaw) : null,
      completionNotes: String(req.body.completionNotes || '').trim() || null,
    });
      res.redirect(303, `/admin/requests/${req.params.id}?msg=completed`);
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      return renderRequest(req, res, req.params.id, err.message).catch(next);
    }
    next(err);
  }
});

router.post('/requests/:id/remind-landlord', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.remindLandlord(req.token, req.params.id);
    res.redirect(303, `/admin/requests/${req.params.id}?msg=reminded`);
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      return renderRequest(req, res, req.params.id, err.message).catch(next);
    }
    next(err);
  }
});


// ---------------------------------------------------------------- vendors & technicians
const TRADES = [
  'PLUMBING', 'ELECTRICAL', 'CARPENTRY', 'PAINTING', 'SECURITY', 'CLEANING',
  'LIFT_GENERATOR', 'STRUCTURAL', 'INSTALLATION', 'APPLIANCE', 'PEST_CONTROL',
  'ROOFING', 'GENERAL_REPAIR', 'OTHER',
];

router.get('/vendors', async (req, res, next) => {
  try {
    const vendors = await api.vendors(req.token, false);
    res.render('admin/vendors', { title: 'Vendors & technicians', vendors, trades: TRADES, formError: null });
  } catch (err) {
    next(err);
  }
});

router.post('/vendors', async (req, res, next) => {
  const body = {
    fullName: String(req.body.fullName || '').trim(),
    companyName: String(req.body.companyName || '').trim() || null,
    trade: String(req.body.trade || 'GENERAL_REPAIR'),
    phone: String(req.body.phone || '').trim(),
    email: String(req.body.email || '').trim() || null,
    notes: String(req.body.notes || '').trim() || null,
  };
  try {
    await api.createVendor(req.token, body);
    res.redirect(303, '/admin/vendors?msg=vendorCreated');
  } catch (err) {
    if (err instanceof ApiError && err.status === 400) {
      const vendors = await api.vendors(req.token, false).catch(() => []);
      return res.status(400).render('admin/vendors', {
        title: 'Vendors & technicians', vendors, trades: TRADES, formError: err.message,
      });
    }
    next(err);
  }
});

router.post('/vendors/:id/toggle', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.toggleVendor(req.token, req.params.id);
    res.redirect(303, '/admin/vendors?msg=vendorToggled');
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------- cleaning catalog & bookings
router.get('/cleaning', async (req, res, next) => {
  try {
    const [catalog, bookings, cleaners] = await Promise.all([
      api.cleaningCatalog(req.token),
      api.cleaningBookings(req.token),
      api.vendors(req.token, true, 'CLEANING').catch(() => []),
    ]);
    res.render('admin/cleaning', {
      title: 'Cleaning service',
      catalog,
      bookings,
      cleaners,
      formError: req.query.err || null,
    });
  } catch (err) {
    next(err);
  }
});

router.post('/cleaning/catalog', async (req, res, next) => {
  try {
    await api.createCleaningItem(req.token, {
      code: String(req.body.code || '').trim(),
      name: String(req.body.name || '').trim(),
      description: String(req.body.description || '').trim() || null,
      basePrice: Number(req.body.basePrice || 0),
      pricePerBedroom: Number(req.body.pricePerBedroom || 0),
      durationMinutes: Number(req.body.durationMinutes || 120),
    });
    res.redirect(303, '/admin/cleaning?msg=cleaningCreated');
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      return res.redirect(303, `/admin/cleaning?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

router.post('/cleaning/catalog/:id/edit', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.updateCleaningItem(req.token, req.params.id, {
      name: String(req.body.name || '').trim(),
      description: String(req.body.description || '').trim() || null,
      basePrice: Number(req.body.basePrice || 0),
      pricePerBedroom: Number(req.body.pricePerBedroom || 0),
      durationMinutes: Number(req.body.durationMinutes || 120),
    });
    res.redirect(303, '/admin/cleaning?msg=cleaningUpdatedPrice');
  } catch (err) {
    if (err instanceof ApiError && [400, 404].includes(err.status)) {
      return res.redirect(303, `/admin/cleaning?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

router.post('/cleaning/catalog/:id/toggle', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.toggleCleaningItem(req.token, req.params.id);
    res.redirect(303, '/admin/cleaning?msg=cleaningToggled');
  } catch (err) {
    next(err);
  }
});

router.post('/cleaning/bookings/:id/status', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.updateCleaningBooking(req.token, req.params.id, {
      cleanerId: req.body.cleanerId ? Number(req.body.cleanerId) : null,
      status: String(req.body.status || 'CONFIRMED'),
    });
    res.redirect(303, '/admin/cleaning?msg=cleaningUpdated');
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      return res.redirect(303, `/admin/cleaning?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

// ---------------------------------------------------------------- rent, paybills & statements (Phase 4 / 3B)
router.get('/rent', async (req, res, next) => {
  try {
    const [billing, statements, invoices] = await Promise.all([
      api.rentBilling(req.token),
      api.rentStatements(req.token),
      api.feeInvoices(req.token),
    ]);
    const now = new Date();
    const defaultMonth = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
    res.render('admin/rent', {
      title: 'Rent & billing',
      billing,
      statements,
      invoices,
      defaultMonth,
      formError: req.query.err || null,
    });
  } catch (err) {
    next(err);
  }
});

router.post('/rent/properties/:id/billing', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.updatePropertyBilling(req.token, req.params.id, {
      paybillOrTill: String(req.body.paybillOrTill || '').trim() || null,
      accountFormat: String(req.body.accountFormat || '').trim() || null,
      feeType: req.body.feeType === 'FLAT_PER_UNIT' ? 'FLAT_PER_UNIT' : 'PERCENTAGE',
      feeValue: Number(req.body.feeValue || 0),
    });
    res.redirect(303, '/admin/rent?msg=billingSaved');
  } catch (err) {
    if (err instanceof ApiError && [400, 404].includes(err.status)) {
      return res.redirect(303, `/admin/rent?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

router.post('/rent/charges/generate', async (req, res, next) => {
  try {
    await api.generateRentCharges(req.token, String(req.body.billingMonth || '').trim());
    res.redirect(303, '/admin/rent?msg=chargesGenerated');
  } catch (err) {
    if (err instanceof ApiError && err.status === 400) {
      return res.redirect(303, `/admin/rent?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

router.post('/rent/statements', async (req, res, next) => {
  try {
    await api.generateStatement(req.token, {
      propertyId: Number(req.body.propertyId),
      billingMonth: String(req.body.billingMonth || '').trim(),
    });
    res.redirect(303, '/admin/rent?msg=statementGenerated');
  } catch (err) {
    if (err instanceof ApiError && [400, 404, 409].includes(err.status)) {
      return res.redirect(303, `/admin/rent?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

router.post('/rent/invoices/:id/paid', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.markInvoicePaid(req.token, req.params.id);
    res.redirect(303, '/admin/rent?msg=invoicePaid');
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------- construction projects (Phase 5)
router.post('/leads/:id/convert-project', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    const proj = await api.convertLeadToProject(req.token, req.params.id, {
      projectName: String(req.body.projectName || '').trim() || null,
      contractValue: Number(req.body.contractValue || 0),
    });
    res.redirect(303, `/admin/projects/${proj.id}?msg=projectCreated`);
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      return renderLead(req, res, req.params.id, err.message).catch(next);
    }
    next(err);
  }
});

router.get('/projects', async (req, res, next) => {
  try {
    const [projects, clients, staff] = await Promise.all([
      api.projects(req.token),
      api.clients(req.token),
      api.users(req.token),
    ]);
    res.render('admin/projects', {
      title: 'Construction projects',
      projects,
      clients: clients.filter((c) => c.active),
      staff,
      formError: req.query.err || null,
    });
  } catch (err) {
    next(err);
  }
});

router.post('/projects', async (req, res, next) => {
  try {
    const created = await api.createProject(req.token, {
      clientId: Number(req.body.clientId),
      name: String(req.body.name || '').trim(),
      location: String(req.body.location || '').trim(),
      description: String(req.body.description || '').trim() || null,
      contractValue: Number(req.body.contractValue || 0),
      contingencyPct: req.body.contingencyPct ? Number(req.body.contingencyPct) : 10,
      startDate: String(req.body.startDate || '').trim() || null,
      targetEndDate: String(req.body.targetEndDate || '').trim() || null,
      siteManagerId: req.body.siteManagerId ? Number(req.body.siteManagerId) : null,
    });
    res.redirect(303, `/admin/projects/${created.id}?msg=projectCreated`);
  } catch (err) {
    if (err instanceof ApiError && [400, 404].includes(err.status)) {
      return res.redirect(303, `/admin/projects?err=${encodeURIComponent(err.message)}`);
    }
    next(err);
  }
});

router.get('/projects/:id', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    const [detail, vendors] = await Promise.all([
      api.projectDetail(req.token, req.params.id),
      api.vendors(req.token, true).catch(() => []),
    ]);
    res.render('admin/project', {
      title: detail.project.name,
      detail,
      vendors,
      formError: req.query.err || null,
    });
  } catch (err) {
    if (err instanceof ApiError && err.status === 404) return next();
    next(err);
  }
});

router.post('/projects/:id/status', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.updateProjectStatus(req.token, req.params.id, String(req.body.status || 'ACTIVE'));
    res.redirect(303, `/admin/projects/${req.params.id}?msg=projectUpdated`);
  } catch (err) {
    next(err);
  }
});

router.post('/projects/:id/stages', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.addProjectStage(req.token, req.params.id, {
      name: String(req.body.name || '').trim(),
      sortOrder: Number(req.body.sortOrder || 1),
      targetDate: String(req.body.targetDate || '').trim() || null,
    });
    res.redirect(303, `/admin/projects/${req.params.id}?msg=stageAdded`);
  } catch (err) {
    next(err);
  }
});

router.post('/projects/:id/stages/:stageId/status', async (req, res, next) => {
  if (!isId(req.params.id) || !isId(req.params.stageId)) return next();
  try {
    await api.updateProjectStage(req.token, req.params.id, req.params.stageId, String(req.body.status || 'IN_PROGRESS'));
    res.redirect(303, `/admin/projects/${req.params.id}?msg=projectUpdated`);
  } catch (err) {
    next(err);
  }
});

router.post('/projects/:id/budget', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.addBudgetLine(req.token, req.params.id, {
      category: String(req.body.category || '').trim(),
      description: String(req.body.description || '').trim(),
      estimatedAmount: Number(req.body.estimatedAmount || 0),
      actualAmount: req.body.actualAmount ? Number(req.body.actualAmount) : 0,
    });
    res.redirect(303, `/admin/projects/${req.params.id}?msg=budgetAdded`);
  } catch (err) {
    next(err);
  }
});

router.post('/projects/:id/updates', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.addSiteUpdate(req.token, req.params.id, {
      stageId: req.body.stageId ? Number(req.body.stageId) : null,
      title: String(req.body.title || '').trim(),
      notes: String(req.body.notes || '').trim(),
      photoUrl: String(req.body.photoUrl || '').trim() || null,
    });
    res.redirect(303, `/admin/projects/${req.params.id}?msg=siteUpdateAdded`);
  } catch (err) {
    next(err);
  }
});

router.post('/projects/:id/subcontractors', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.addSubcontractor(req.token, req.params.id, {
      vendorId: req.body.vendorId ? Number(req.body.vendorId) : null,
      companyOrName: String(req.body.companyOrName || '').trim(),
      trade: String(req.body.trade || '').trim(),
      phone: String(req.body.phone || '').trim() || null,
      agreedAmount: req.body.agreedAmount ? Number(req.body.agreedAmount) : null,
    });
    res.redirect(303, `/admin/projects/${req.params.id}?msg=subcontractorAdded`);
  } catch (err) {
    next(err);
  }
});

router.post('/projects/:id/certificates', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.issueCertificate(req.token, req.params.id, {
      stageId: req.body.stageId ? Number(req.body.stageId) : null,
      title: String(req.body.title || '').trim(),
      amount: Number(req.body.amount || 0),
    });
    res.redirect(303, `/admin/projects/${req.params.id}?msg=certIssued`);
  } catch (err) {
    next(err);
  }
});

router.post('/projects/:id/certificates/:certId/paid', async (req, res, next) => {
  if (!isId(req.params.id) || !isId(req.params.certId)) return next();
  try {
    await api.markCertificatePaid(req.token, req.params.id, req.params.certId);
    res.redirect(303, `/admin/projects/${req.params.id}?msg=certPaid`);
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------- reporting & analytics (Phase 6)
router.get('/reports', async (req, res, next) => {
  try {
    const report = await api.reportsSummary(req.token);
    res.render('admin/reports', { title: 'Reports & analytics', report });
  } catch (err) {
    next(err);
  }
});

// ---------------------------------------------------------------- staff (admins only; the API enforces this too)
router.get('/users', async (req, res, next) => {
  if (req.user.role !== 'ADMIN') return res.status(403).render('error', { title: 'Not allowed', code: 403, message: 'Only administrators can manage staff.' });
  try {
    const staff = await api.users(req.token);
    res.render('admin/users', { title: 'Staff', staff, form: {}, errors: {}, formError: null });
  } catch (err) {
    next(err);
  }
});

router.post('/users', async (req, res, next) => {
  if (req.user.role !== 'ADMIN') return res.status(403).render('error', { title: 'Not allowed', code: 403, message: 'Only administrators can manage staff.' });
  const body = {
    fullName: String(req.body.fullName || '').trim(),
    email: String(req.body.email || '').trim(),
    password: String(req.body.password || ''),
    role: req.body.role === 'ADMIN' ? 'ADMIN' : 'STAFF',
  };
  try {
    await api.createUser(req.token, body);
    res.redirect(303, '/admin/users?msg=created');
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      const staff = await api.users(req.token).catch(() => []);
      return res.status(err.status).render('admin/users', {
        title: 'Staff', staff, form: { ...body, password: '' }, errors: err.fieldErrors || {}, formError: err.fieldErrors ? null : err.message,
      });
    }
    next(err);
  }
});

// ---------------------------------------------------------------- properties, units & tenancies
router.get('/properties', async (req, res, next) => {
  try {
    const [clients, properties] = await Promise.all([api.clients(req.token), api.properties(req.token)]);
    res.render('admin/properties', {
      title: 'Properties & owners',
      clients,
      properties,
      inviteToken: req.query.invite || null,
      formError: null,
    });
  } catch (err) {
    next(err);
  }
});

router.post('/clients', async (req, res, next) => {
  const body = {
    fullName: String(req.body.fullName || '').trim(),
    companyName: String(req.body.companyName || '').trim() || null,
    email: String(req.body.email || '').trim() || null,
    phone: String(req.body.phone || '').trim(),
    clientType: 'LANDLORD',
    createLogin: req.body.createLogin === 'on',
    rentCollectionMethod: String(req.body.rentCollectionMethod || '').trim() || null,
    paybillOrTill: String(req.body.paybillOrTill || '').trim() || null,
    accountFormat: String(req.body.accountFormat || '').trim() || null,
  };
  try {
    const created = await api.createClient(req.token, body);
    const invite = created.inviteToken ? `&invite=${encodeURIComponent(created.inviteToken)}` : '';
    res.redirect(303, `/admin/properties?msg=clientCreated${invite}`);
  } catch (err) {
    if (err instanceof ApiError && [400, 409].includes(err.status)) {
      const [clients, properties] = await Promise.all([
        api.clients(req.token).catch(() => []),
        api.properties(req.token).catch(() => []),
      ]);
      return res.status(err.status).render('admin/properties', {
        title: 'Properties & owners', clients, properties, inviteToken: null, formError: err.message,
      });
    }
    next(err);
  }
});

router.post('/clients/:id/resend-invite', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    const updated = await api.resendClientInvite(req.token, req.params.id);
    const invite = updated.inviteToken ? `&invite=${encodeURIComponent(updated.inviteToken)}` : '';
    res.redirect(303, `/admin/properties?msg=inviteSent${invite}`);
  } catch (err) {
    if (err instanceof ApiError && [404, 409].includes(err.status)) {
      return res.redirect(303, '/admin/properties');
    }
    next(err);
  }
});

router.post('/clients/:id/terminate', async (req, res, next) => {
  if (!isId(req.params.id)) return next();
  try {
    await api.terminateClient(req.token, req.params.id);
    res.redirect(303, '/admin/properties?msg=clientTerminated');
  } catch (err) {
    if (err instanceof ApiError && err.status === 404) {
      return res.redirect(303, '/admin/properties');
    }
    next(err);
  }
});

router.post('/properties', async (req, res, next) => {
  const body = {
    clientId: Number(req.body.clientId),
    name: String(req.body.name || '').trim(),
    address: String(req.body.address || '').trim(),
    county: String(req.body.county || '').trim(),
    segment: req.body.segment === 'COMMERCIAL' ? 'COMMERCIAL' : 'RESIDENTIAL',
    unitCount: Number(req.body.unitCount || 1),
  };
  try {
    const created = await api.createProperty(req.token, body);
    res.redirect(303, `/admin/properties/${created.id}?msg=propertyCreated`);
  } catch (err) {
    if (err instanceof ApiError && [400, 404, 409].includes(err.status)) {
      const [clients, properties] = await Promise.all([
        api.clients(req.token).catch(() => []),
        api.properties(req.token).catch(() => []),
      ]);
      return res.status(err.status).render('admin/properties', {
        title: 'Properties & owners', clients, properties, inviteToken: null, formError: err.message,
      });
    }
    next(err);
  }
});

async function renderProperty(req, res, id, formError = null, inviteToken = null) {
  const [properties, units, tenancies, media] = await Promise.all([
    api.properties(req.token),
    api.propertyUnits(req.token, id),
    api.propertyTenancies(req.token, id),
    api.propertyMedia(req.token, id).catch(() => []),
  ]);
  const property = properties.find((p) => String(p.id) === String(id));
  if (!property) {
    return res.status(404).render('error', { title: 'Not found', code: 404, message: 'Property not found.' });
  }
  res.render('admin/property', {
    title: property.name,
    property,
    units,
    tenancies,
    media,
    inviteToken,
    formError,
  });
}

router.get('/properties/:id', async (req, res, next) => {
  if (!isId(req.params.id)) return res.status(404).render('error', { title: 'Not found', code: 404, message: 'Property not found.' });
  renderProperty(req, res, req.params.id, null, req.query.invite || null).catch(next);
});

router.post('/properties/:id/units',
  express.raw({ type: 'multipart/form-data', limit: '100mb' }),
  async (req, res, next) => {
    if (!isId(req.params.id)) return res.status(404).render('error', { title: 'Not found', code: 404, message: 'Property not found.' });
    try {
      let fields = req.body || {};
      let files = [];
      if (Buffer.isBuffer(req.body)) {
        const form = await new Response(req.body, {
          headers: { 'content-type': req.headers['content-type'] },
        }).formData();
        fields = {
          unitNumber: form.get('unitNumber'),
          floorLabel: form.get('floorLabel'),
          unitType: form.get('unitType'),
          monthlyRent: form.get('monthlyRent'),
        };
        files = form.getAll('files').filter((f) => f && typeof f !== 'string' && f.size > 0);
      }

      const rentRaw = String(fields.monthlyRent || '').trim();
      const body = {
        unitNumber: String(fields.unitNumber || '').trim(),
        floorLabel: String(fields.floorLabel || '').trim() || null,
        unitType: String(fields.unitType || '').trim() || null,
        monthlyRent: rentRaw ? Number(rentRaw) : null,
      };

      const createdUnit = await api.createUnit(req.token, req.params.id, body);
      if (files.length) {
        const mediaForm = new FormData();
        mediaForm.set('unitId', String(createdUnit.id));
        files.forEach((f) => mediaForm.append('files', f, f.name));
        await api.uploadFormData(`/api/v1/admin/properties/${req.params.id}/media/batch`, {
          token: req.token,
          formData: mediaForm,
        });
      }
      res.redirect(303, `/admin/properties/${req.params.id}?msg=unitCreated`);
    } catch (err) {
      if (err instanceof ApiError && [400, 404, 409].includes(err.status)) {
        return renderProperty(req, res, req.params.id, err.message).catch(next);
      }
      next(err);
    }
  });

router.post('/properties/:id/units/import', async (req, res, next) => {
  if (!isId(req.params.id)) return res.status(404).render('error', { title: 'Not found', code: 404, message: 'Property not found.' });
  try {
    await api.importUnits(req.token, req.params.id, String(req.body.csv || ''));
    res.redirect(303, `/admin/properties/${req.params.id}?msg=unitsImported`);
  } catch (err) {
    if (err instanceof ApiError && err.status === 400) {
      return renderProperty(req, res, req.params.id, err.message).catch(next);
    }
    next(err);
  }
});

router.post('/properties/:id/tenancies', async (req, res, next) => {
  if (!isId(req.params.id)) return res.status(404).render('error', { title: 'Not found', code: 404, message: 'Property not found.' });
  const body = {
    unitId: Number(req.body.unitId),
    fullName: String(req.body.fullName || '').trim(),
    email: String(req.body.email || '').trim() || null,
    phone: String(req.body.phone || '').trim(),
    startDate: String(req.body.startDate || '').trim(),
  };
  try {
    const created = await api.createTenancy(req.token, body);
    const invite = created.inviteToken ? `&invite=${encodeURIComponent(created.inviteToken)}` : '';
    res.redirect(303, `/admin/properties/${req.params.id}?msg=tenancyCreated${invite}`);
  } catch (err) {
    if (err instanceof ApiError && [400, 404, 409].includes(err.status)) {
      return renderProperty(req, res, req.params.id, err.message).catch(next);
    }
    next(err);
  }
});

router.post('/properties/:id/tenancies/:tenancyId/end', async (req, res, next) => {
  if (!isId(req.params.id) || !isId(req.params.tenancyId)) return res.status(404).render('error', { title: 'Not found', code: 404, message: 'Not found.' });
  try {
    await api.endTenancy(req.token, req.params.tenancyId);
    res.redirect(303, `/admin/properties/${req.params.id}?msg=tenancyEnded`);
  } catch (err) {
    next(err);
  }
});

router.post('/properties/:id/tenancies/:tenancyId/resend-invite', async (req, res, next) => {
  if (!isId(req.params.id) || !isId(req.params.tenancyId)) return res.status(404).render('error', { title: 'Not found', code: 404, message: 'Not found.' });
  try {
    const updated = await api.resendTenancyInvite(req.token, req.params.tenancyId);
    const invite = updated.inviteToken ? `&invite=${encodeURIComponent(updated.inviteToken)}` : '';
    res.redirect(303, `/admin/properties/${req.params.id}?msg=inviteSent${invite}`);
  } catch (err) {
    next(err);
  }
});

router.post('/properties/:id/units/:unitId/toggle-listing', async (req, res, next) => {
  if (!isId(req.params.id) || !isId(req.params.unitId)) return res.status(404).render('error', { title: 'Not found', code: 404, message: 'Not found.' });
  try {
    await api.toggleUnitListing(req.token, req.params.id, req.params.unitId);
    res.redirect(303, `/admin/properties/${req.params.id}?msg=listingToggled`);
  } catch (err) {
    if (err instanceof ApiError && err.status === 409) {
      return renderProperty(req, res, req.params.id, err.message).catch(next);
    }
    next(err);
  }
});

router.post('/properties/:id/media',
  express.raw({ type: 'multipart/form-data', limit: '100mb' }),
  async (req, res, next) => {
    if (!isId(req.params.id)) return res.status(404).render('error', { title: 'Not found', code: 404, message: 'Not found.' });
    try {
      await api.uploadMultipart(`/api/v1/admin/properties/${req.params.id}/media/batch`, {
        token: req.token,
        contentType: req.headers['content-type'],
        rawBody: req.body,
      });
      res.redirect(303, `/admin/properties/${req.params.id}?msg=mediaUploaded`);
    } catch (err) {
      if (err instanceof ApiError && [400, 404].includes(err.status)) {
        return renderProperty(req, res, req.params.id, err.message).catch(next);
      }
      next(err);
    }
  });

router.get('/properties/:id/media/:mediaId', async (req, res, next) => {
  if (!isId(req.params.id) || !isId(req.params.mediaId)) return res.status(404).end();
  try {
    await api.streamMedia(`/api/v1/admin/properties/${req.params.id}/media/${req.params.mediaId}`, { token: req.token }, res);
  } catch (err) {
    next(err);
  }
});

router.post('/properties/:id/media/:mediaId/delete', async (req, res, next) => {
  if (!isId(req.params.id) || !isId(req.params.mediaId)) return res.status(404).end();
  try {
    await api.deletePropertyMedia(req.token, req.params.id, req.params.mediaId);
    res.redirect(303, `/admin/properties/${req.params.id}?msg=mediaDeleted`);
  } catch (err) {
    next(err);
  }
});

router.post('/properties/:id/location', async (req, res, next) => {
  if (!isId(req.params.id)) return res.status(404).end();
  const latRaw = String(req.body.latitude || '').trim();
  const lngRaw = String(req.body.longitude || '').trim();
  try {
    await api.updatePropertyLocation(req.token, req.params.id, {
      latitude: latRaw ? Number(latRaw) : null,
      longitude: lngRaw ? Number(lngRaw) : null,
    });
    res.redirect(303, `/admin/properties/${req.params.id}?msg=locationSaved`);
  } catch (err) {
    if (err instanceof ApiError && err.status === 400) {
      return renderProperty(req, res, req.params.id, err.message).catch(next);
    }
    next(err);
  }
});

module.exports = router;
