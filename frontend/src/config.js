require('dotenv').config();

const prod = process.env.NODE_ENV === 'production';

function required(name) {
  const value = process.env[name];
  if (!value) {
    console.error(`Missing required environment variable ${name}. See .env.example.`);
    process.exit(1);
  }
  return value;
}

const cookieSecret = required('COOKIE_SECRET');
if (cookieSecret.length < 32) {
  console.error('COOKIE_SECRET must be at least 32 characters.');
  process.exit(1);
}

module.exports = {
  prod,
  port: Number(process.env.PORT || 3000),
  apiBase: (process.env.API_BASE_URL || 'http://localhost:8080').replace(/\/$/, ''),
  publicKey: required('PUBLIC_API_KEY'),
  cookieSecret,
  trustProxy: process.env.TRUST_PROXY || '',
  site: {
    name: 'Kezara Property and Infrastructure Group',
    short: 'Kezara',
    phone: process.env.CONTACT_PHONE || '',
    whatsapp: (process.env.WHATSAPP_NUMBER || '').replace(/\D/g, ''),
    email: process.env.CONTACT_EMAIL || '',
    address: process.env.CONTACT_ADDRESS || '',
    earb: process.env.EARB_NO || '',
    nca: process.env.NCA_NO || '',
  },
};
