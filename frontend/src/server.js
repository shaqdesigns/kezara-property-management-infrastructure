const path = require('path');
const express = require('express');
const helmet = require('helmet');
const cookieParser = require('cookie-parser');
const rateLimit = require('express-rate-limit');

const config = require('./config');
const { ApiError } = require('./api');
const { csrf } = require('./security');
const { services } = require('./content');

const app = express();

if (config.trustProxy) {
  app.set('trust proxy', /^\d+$/.test(config.trustProxy) ? Number(config.trustProxy) : config.trustProxy);
}
app.disable('x-powered-by');
app.set('view engine', 'ejs');
app.set('views', path.join(__dirname, 'views'));

// No inline scripts or styles anywhere, so the CSP can stay strict.
app.use(
  helmet({
    contentSecurityPolicy: {
      useDefaults: true,
      directives: {
        'default-src': ["'self'"],
        'script-src': ["'self'"],
        'style-src': ["'self'"],
        'img-src': ["'self'", 'data:'],
        'frame-src': ["'self'", 'https://www.openstreetmap.org'],
        'form-action': ["'self'"],
        'frame-ancestors': ["'none'"],
        'upgrade-insecure-requests': config.prod ? [] : null,
      },
    },
  })
);

app.use(express.urlencoded({ extended: false, limit: '20kb' }));
app.use(cookieParser());
app.use(express.static(path.join(__dirname, '..', 'public'), { maxAge: config.prod ? '7d' : 0 }));

app.get('/healthz', (req, res) => res.type('text').send('ok'));

// Helpers available to every view
const dateFormat = new Intl.DateTimeFormat('en-KE', {
  dateStyle: 'medium',
  timeStyle: 'short',
  timeZone: 'Africa/Nairobi',
});
app.use((req, res, next) => {
  res.locals.site = config.site;
  res.locals.services = services;
  res.locals.currentPath = req.path;
  res.locals.baseUrl = `${req.protocol}://${req.get('host')}`;
  res.locals.title = '';
  res.locals.pretty = (s) =>
    String(s || '')
      .replace(/_/g, ' ')
      .toLowerCase()
      .replace(/^\w/, (c) => c.toUpperCase());
  res.locals.fmtDate = (iso) => (iso ? dateFormat.format(new Date(iso)) : '');
  next();
});

app.use(csrf);

const formLimiter = rateLimit({
  windowMs: 15 * 60 * 1000,
  limit: 30,
  standardHeaders: true,
  legacyHeaders: false,
  handler: (req, res) =>
    res.status(429).render('error', {
      title: 'Please slow down',
      code: 429,
      message: 'Too many attempts. Please wait a few minutes and try again.',
    }),
});
app.post(['/quote', '/request', '/track', '/admin/login', '/portal/login', '/portal/set-password', '/portal/forgot-password'], formLimiter);

app.use('/admin', require('./routes/admin'));
app.use('/portal', require('./routes/portal'));
app.use('/', require('./routes/public'));

app.use((req, res) => {
  res.status(404).render('error', {
    title: 'Page not found',
    code: 404,
    message: 'We could not find that page.',
  });
});

// eslint-disable-next-line no-unused-vars
app.use((err, req, res, next) => {
  if (err instanceof ApiError) {
    if (err.status === 401 && req.path.startsWith('/admin')) {
      res.clearCookie('kz_token', { path: '/admin' });
      return res.redirect(303, '/admin/login');
    }
    if (err.status === 401 && req.path.startsWith('/portal')) {
      res.clearCookie('kz_portal_token', { path: '/portal' });
      return res.redirect(303, '/portal/login');
    }
    const status = err.status >= 500 ? 503 : err.status;
    return res.status(status).render('error', {
      title: 'Something went wrong',
      code: status,
      message:
        err.status === 403
          ? 'You do not have permission to do that.'
          : err.status >= 500
            ? 'Our system is not responding right now. Please try again shortly.'
            : err.message,
    });
  }
  console.error(err);
  res.status(500).render('error', {
    title: 'Something went wrong',
    code: 500,
    message: 'Something went wrong on our side. Please try again.',
  });
});

app.listen(config.port, () => {
  console.log(`Kezara web running on http://localhost:${config.port}`);
});
