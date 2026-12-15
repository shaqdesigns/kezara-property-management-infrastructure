// Thin client for the Spring Boot API. Used only on the server: the browser never sees the API key.
const config = require('./config');

class ApiError extends Error {
  constructor(status, message, fieldErrors) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors || null;
  }
}

async function call(method, path, { body, token, ip, query } = {}) {
  const url = new URL(config.apiBase + path);
  for (const [key, value] of Object.entries(query || {})) {
    if (value !== undefined && value !== null && value !== '') url.searchParams.set(key, value);
  }
  const headers = { Accept: 'application/json', 'X-Public-Key': config.publicKey };
  if (ip) headers['X-Client-IP'] = ip;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (token) headers.Authorization = `Bearer ${token}`;

  let res;
  try {
    res = await fetch(url, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal: AbortSignal.timeout(10000),
    });
  } catch (err) {
    throw new ApiError(503, 'We could not reach our system. Please try again shortly.');
  }

  const text = await res.text();
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch (err) {
    data = null;
  }
  if (!res.ok) {
    throw new ApiError(res.status, (data && data.message) || 'Request failed', data && data.fieldErrors);
  }
  return data;
}

module.exports = {
  ApiError,
  // public
  createLead: (body, ip) => call('POST', '/api/v1/public/leads', { body, ip }),
  createRequest: (body, ip) => call('POST', '/api/v1/public/requests', { body, ip }),
  track: (reference, phone, ip) =>
    call('GET', `/api/v1/public/requests/${encodeURIComponent(reference)}`, { query: { phone }, ip }),
  listings: (query, ip) => call('GET', '/api/v1/public/listings', { query, ip }),
  streamMedia: async (path, { token, ip } = {}, res) => {
    const headers = { 'X-Public-Key': config.publicKey };
    if (ip) headers['X-Client-IP'] = ip;
    if (token) headers.Authorization = `Bearer ${token}`;
    const upstream = await fetch(config.apiBase + path, { headers, signal: AbortSignal.timeout(15000) });
    if (!upstream.ok) return res.status(upstream.status).end();
    const ct = upstream.headers.get('content-type');
    if (ct) res.setHeader('Content-Type', ct);
    const buf = Buffer.from(await upstream.arrayBuffer());
    return res.send(buf);
  },
  uploadMultipart: async (path, { token, contentType, rawBody }) => {
    const res = await fetch(config.apiBase + path, {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'X-Public-Key': config.publicKey,
        Authorization: `Bearer ${token}`,
        'Content-Type': contentType,
      },
      body: rawBody,
      signal: AbortSignal.timeout(25000),
    });
    const text = await res.text();
    let data = null;
    try { data = text ? JSON.parse(text) : null; } catch (e) { data = null; }
    if (!res.ok) throw new ApiError(res.status, (data && data.message) || 'Upload failed', data && data.fieldErrors);
    return data;
  },
  uploadFormData: async (path, { token, formData }) => {
    const res = await fetch(config.apiBase + path, {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'X-Public-Key': config.publicKey,
        Authorization: `Bearer ${token}`,
      },
      body: formData,
      signal: AbortSignal.timeout(25000),
    });
    const text = await res.text();
    let data = null;
    try { data = text ? JSON.parse(text) : null; } catch (e) { data = null; }
    if (!res.ok) throw new ApiError(res.status, (data && data.message) || 'Upload failed', data && data.fieldErrors);
    return data;
  },
  // staff
  login: (email, password, ip) => call('POST', '/api/v1/auth/login', { body: { email, password }, ip }),
  me: (token) => call('GET', '/api/v1/auth/me', { token }),
  summary: (token) => call('GET', '/api/v1/admin/dashboard/summary', { token }),
  leads: (token, query) => call('GET', '/api/v1/admin/leads', { token, query }),
  lead: (token, id) => call('GET', `/api/v1/admin/leads/${id}`, { token }),
  setLeadStatus: (token, id, body) => call('PATCH', `/api/v1/admin/leads/${id}/status`, { token, body }),
  assignLead: (token, id, userId) => call('PATCH', `/api/v1/admin/leads/${id}/assignee`, { token, body: { userId } }),
  requests: (token, query) => call('GET', '/api/v1/admin/requests', { token, query }),
  request: (token, id) => call('GET', `/api/v1/admin/requests/${id}`, { token }),
  setRequestStatus: (token, id, body) => call('PATCH', `/api/v1/admin/requests/${id}/status`, { token, body }),
  assignRequest: (token, id, userId) =>
    call('PATCH', `/api/v1/admin/requests/${id}/assignee`, { token, body: { userId } }),
  users: (token) => call('GET', '/api/v1/admin/users', { token }),
  createUser: (token, body) => call('POST', '/api/v1/admin/users', { token, body }),
  // auth (portal)
  setPassword: (body, ip) => call('POST', '/api/v1/auth/set-password', { body, ip }),
  forgotPassword: (email, ip) => call('POST', '/api/v1/auth/forgot-password', { body: { email }, ip }),
  changePassword: (token, body) => call('POST', '/api/v1/auth/change-password', { token, body }),
  // admin: clients, properties, units, tenancies
  clients: (token) => call('GET', '/api/v1/admin/clients', { token }),
  createClient: (token, body) => call('POST', '/api/v1/admin/clients', { token, body }),
  resendClientInvite: (token, id) => call('POST', `/api/v1/admin/clients/${id}/resend-invite`, { token }),
  terminateClient: (token, id) => call('POST', `/api/v1/admin/clients/${id}/terminate`, { token }),
  properties: (token) => call('GET', '/api/v1/admin/properties', { token }),
  createProperty: (token, body) => call('POST', '/api/v1/admin/properties', { token, body }),
  updatePropertyLocation: (token, id, body) =>
    call('PUT', `/api/v1/admin/properties/${id}/location`, { token, body }),
  propertyUnits: (token, id) => call('GET', `/api/v1/admin/properties/${id}/units`, { token }),
  createUnit: (token, id, body) => call('POST', `/api/v1/admin/properties/${id}/units`, { token, body }),
  toggleUnitListing: (token, propertyId, unitId) =>
    call('POST', `/api/v1/admin/properties/${propertyId}/units/${unitId}/toggle-listing`, { token }),
  propertyMedia: (token, id) => call('GET', `/api/v1/admin/properties/${id}/media`, { token }),
  deletePropertyMedia: (token, propertyId, mediaId) =>
    call('DELETE', `/api/v1/admin/properties/${propertyId}/media/${mediaId}`, { token }),
  importUnits: (token, id, csv) => call('POST', `/api/v1/admin/properties/${id}/units/import`, { token, body: { csv } }),
  propertyTenancies: (token, id) => call('GET', `/api/v1/admin/properties/${id}/tenancies`, { token }),
  createTenancy: (token, body) => call('POST', '/api/v1/admin/tenancies', { token, body }),
  endTenancy: (token, id) => call('POST', `/api/v1/admin/tenancies/${id}/end`, { token }),
  resendTenancyInvite: (token, id) => call('POST', `/api/v1/admin/tenancies/${id}/resend-invite`, { token }),
  // landlord portal
  landlordProperties: (token) => call('GET', '/api/v1/landlord/properties', { token }),
  landlordUnits: (token, id) => call('GET', `/api/v1/landlord/properties/${id}/units`, { token }),
  landlordTenants: (token) => call('GET', '/api/v1/landlord/tenants', { token }),
  landlordCreateTenant: (token, body) => call('POST', '/api/v1/landlord/tenants', { token, body }),
  landlordResendInvite: (token, id) => call('POST', `/api/v1/landlord/tenants/${id}/resend-invite`, { token }),
  landlordEndTenancy: (token, id) => call('POST', `/api/v1/landlord/tenancies/${id}/end`, { token }),
  landlordRequests: (token, status) => call('GET', '/api/v1/landlord/requests', { token, query: { status } }),
  landlordApproveRequest: (token, id, body) =>
    call('POST', `/api/v1/landlord/requests/${id}/approve`, { token, body }),
  landlordDeclineRequest: (token, id, reason) =>
    call('POST', `/api/v1/landlord/requests/${id}/decline`, { token, body: { reason } }),
  landlordGetRule: (token, propertyId) =>
    call('GET', `/api/v1/landlord/properties/${propertyId}/approval-rules`, { token }),
  landlordUpdateRule: (token, propertyId, body) =>
    call('PUT', `/api/v1/landlord/properties/${propertyId}/approval-rules`, { token, body }),
  landlordPayments: (token) => call('GET', '/api/v1/landlord/payments', { token }),
  landlordConfirmPayment: (token, id) => call('POST', `/api/v1/landlord/payments/${id}/confirm`, { token }),
  landlordRejectPayment: (token, id, reason) =>
    call('POST', `/api/v1/landlord/payments/${id}/reject`, { token, body: { reason } }),
  landlordStatements: (token) => call('GET', '/api/v1/landlord/statements', { token }),
  landlordProjects: (token) => call('GET', '/api/v1/landlord/projects', { token }),
  landlordProjectDetail: (token, id) => call('GET', `/api/v1/landlord/projects/${id}`, { token }),
  landlordPropertyMedia: (token, id) => call('GET', `/api/v1/landlord/properties/${id}/media`, { token }),
  landlordConfirmListing: (token, id, confirmed) =>
    call('POST', `/api/v1/landlord/properties/${id}/confirm-listing`, { token, query: { confirmed } }),
  landlordGetRentCollection: (token) => call('GET', '/api/v1/landlord/rent-collection', { token }),
  landlordSaveRentCollection: (token, body) => call('PUT', '/api/v1/landlord/rent-collection', { token, body }),
  // admin: vendors & dispatch
  vendors: (token, activeOnly, trade) =>
    call('GET', '/api/v1/admin/vendors', { token, query: trade ? { activeOnly, trade } : { activeOnly } }),
  createVendor: (token, body) => call('POST', '/api/v1/admin/vendors', { token, body }),
  toggleVendor: (token, id) => call('POST', `/api/v1/admin/vendors/${id}/toggle`, { token }),
  quoteRequest: (token, id, body) => call('POST', `/api/v1/admin/requests/${id}/quote`, { token, body }),
  scheduleRequest: (token, id, body) => call('POST', `/api/v1/admin/requests/${id}/schedule`, { token, body }),
  completeRequest: (token, id, body) => call('POST', `/api/v1/admin/requests/${id}/complete`, { token, body }),
  remindLandlord: (token, id) => call('POST', `/api/v1/admin/requests/${id}/remind-landlord`, { token }),
  // tenant portal
  tenantUnit: (token) => call('GET', '/api/v1/tenant/unit', { token }),
  tenantRequests: (token) => call('GET', '/api/v1/tenant/requests', { token }),
  tenantCreateRequest: (token, body) => call('POST', '/api/v1/tenant/requests', { token, body }),
  tenantCleaningCatalog: (token) => call('GET', '/api/v1/tenant/cleaning/catalog', { token }),
  tenantCleaningBookings: (token) => call('GET', '/api/v1/tenant/cleaning/bookings', { token }),
  tenantBookCleaning: (token, body) => call('POST', '/api/v1/tenant/cleaning/bookings', { token, body }),
  tenantCancelCleaning: (token, id) => call('POST', `/api/v1/tenant/cleaning/bookings/${id}/cancel`, { token }),
  tenantRent: (token) => call('GET', '/api/v1/tenant/rent', { token }),
  tenantSubmitPayment: (token, body) => call('POST', '/api/v1/tenant/rent/payments', { token, body }),
  // admin: cleaning
  cleaningCatalog: (token) => call('GET', '/api/v1/admin/cleaning/catalog', { token }),
  createCleaningItem: (token, body) => call('POST', '/api/v1/admin/cleaning/catalog', { token, body }),
  updateCleaningItem: (token, id, body) => call('PUT', `/api/v1/admin/cleaning/catalog/${id}`, { token, body }),
  toggleCleaningItem: (token, id) => call('POST', `/api/v1/admin/cleaning/catalog/${id}/toggle`, { token }),
  cleaningBookings: (token) => call('GET', '/api/v1/admin/cleaning/bookings', { token }),
  updateCleaningBooking: (token, id, body) =>
    call('POST', `/api/v1/admin/cleaning/bookings/${id}/status`, { token, body }),
  // admin: rent & statements
  rentBilling: (token) => call('GET', '/api/v1/admin/rent/billing', { token }),
  updatePropertyBilling: (token, id, body) =>
    call('PUT', `/api/v1/admin/rent/properties/${id}/billing`, { token, body }),
  generateRentCharges: (token, billingMonth) =>
    call('POST', '/api/v1/admin/rent/charges/generate', { token, query: { billingMonth } }),
  rentStatements: (token) => call('GET', '/api/v1/admin/rent/statements', { token }),
  generateStatement: (token, body) => call('POST', '/api/v1/admin/rent/statements', { token, body }),
  feeInvoices: (token) => call('GET', '/api/v1/admin/rent/invoices', { token }),
  markInvoicePaid: (token, id) => call('POST', `/api/v1/admin/rent/invoices/${id}/paid`, { token }),
  // admin: construction projects
  projects: (token) => call('GET', '/api/v1/admin/projects', { token }),
  createProject: (token, body) => call('POST', '/api/v1/admin/projects', { token, body }),
  convertLeadToProject: (token, leadId, body) =>
    call('POST', `/api/v1/admin/projects/from-lead/${leadId}`, { token, body }),
  projectDetail: (token, id) => call('GET', `/api/v1/admin/projects/${id}`, { token }),
  updateProjectStatus: (token, id, status) =>
    call('PATCH', `/api/v1/admin/projects/${id}/status`, { token, body: { status } }),
  addProjectStage: (token, id, body) => call('POST', `/api/v1/admin/projects/${id}/stages`, { token, body }),
  updateProjectStage: (token, id, stageId, status) =>
    call('PATCH', `/api/v1/admin/projects/${id}/stages/${stageId}/status`, { token, body: { status } }),
  addBudgetLine: (token, id, body) => call('POST', `/api/v1/admin/projects/${id}/budget`, { token, body }),
  addSiteUpdate: (token, id, body) => call('POST', `/api/v1/admin/projects/${id}/updates`, { token, body }),
  addSubcontractor: (token, id, body) => call('POST', `/api/v1/admin/projects/${id}/subcontractors`, { token, body }),
  issueCertificate: (token, id, body) => call('POST', `/api/v1/admin/projects/${id}/certificates`, { token, body }),
  markCertificatePaid: (token, id, certId) =>
    call('POST', `/api/v1/admin/projects/${id}/certificates/${certId}/paid`, { token }),
  // admin: reports
  reportsSummary: (token) => call('GET', '/api/v1/admin/reports/summary', { token }),
};
