// CSRF protection without extra dependencies: a random per-browser id lives in an httpOnly cookie, and every
// form carries a token that is an HMAC of that id. A forged cross-site POST cannot read the cookie, so it
// cannot produce a matching token.
const crypto = require('crypto');
const config = require('./config');

function sign(sid) {
  return crypto.createHmac('sha256', config.cookieSecret).update(sid).digest('hex');
}

function csrf(req, res, next) {
  let sid = req.cookies.kz_sid;
  if (!sid || !/^[a-f0-9]{48}$/.test(sid)) {
    sid = crypto.randomBytes(24).toString('hex');
    res.cookie('kz_sid', sid, { httpOnly: true, sameSite: 'lax', secure: config.prod, path: '/' });
  }
  const expected = sign(sid);
  res.locals.csrfToken = expected;

  if (req.method === 'POST') {
    const supplied = String((req.body && req.body._csrf) || (req.is('multipart/form-data') && req.query._csrf) || '');
    const ok =
      supplied.length === expected.length &&
      crypto.timingSafeEqual(Buffer.from(supplied), Buffer.from(expected));
    if (!ok) {
      return res.status(403).render('error', {
        title: 'Please try again',
        code: 403,
        message: 'Your form expired. Go back, refresh the page and submit again.',
      });
    }
  }
  next();
}

module.exports = { csrf };
