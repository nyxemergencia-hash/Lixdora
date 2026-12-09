import crypto from 'node:crypto';
import argon2 from 'argon2';
import jwt from 'jsonwebtoken';
import { pool } from './db.js';

const JWT_SECRET = process.env.JWT_SECRET && process.env.JWT_SECRET.length >= 16
  ? process.env.JWT_SECRET
  : crypto.randomBytes(32).toString('hex');

export const ACCESS_TOKEN_TTL_SEC = 15 * 60; // 15 minutos
export const REFRESH_TOKEN_TTL_DAYS = 30;

const ARGON2_OPTIONS = {
  type: argon2.argon2id,
  memoryCost: 65536, // 64 MiB
  timeCost: 3,
  parallelism: 1
};

// Dummy hash precalculado para evitar enumeración por tiempo en login
let dummyHashPromise = null;
function getDummyHash() {
  if (!dummyHashPromise) {
    dummyHashPromise = argon2.hash(crypto.randomBytes(24).toString('hex'), ARGON2_OPTIONS);
  }
  return dummyHashPromise;
}

export async function hashPassword(plainPassword) {
  return argon2.hash(plainPassword, ARGON2_OPTIONS);
}

export async function verifyPassword(hash, plainPassword) {
  try {
    return await argon2.verify(hash, plainPassword);
  } catch {
    return false;
  }
}

export async function dummyVerify() {
  const dummy = await getDummyHash();
  await verifyPassword(dummy, 'invalid-probe-password');
}

export function sha256Hex(value) {
  return crypto.createHash('sha256').update(value, 'utf8').digest('hex');
}

export function generateRefreshToken() {
  return crypto.randomBytes(48).toString('base64url');
}

export function generateResetCode() {
  return String(crypto.randomInt(100000, 1000000));
}

export function signAccessToken(userId) {
  return jwt.sign(
    { sub: userId, type: 'access' },
    JWT_SECRET,
    { expiresIn: ACCESS_TOKEN_TTL_SEC, issuer: 'lixdora-auth' }
  );
}

export function verifyAccessToken(token) {
  const decoded = jwt.verify(token, JWT_SECRET, { issuer: 'lixdora-auth' });
  if (!decoded || typeof decoded !== 'object' || decoded.type !== 'access' || !decoded.sub) {
    throw new Error('Token inválido');
  }
  return String(decoded.sub);
}

export function sanitizeUser(row) {
  return {
    id: row.id,
    username: row.username,
    email: row.email,
    avatarUrl: row.avatar_url || null,
    preferredAudio: row.preferred_audio || 'sub',
    createdAt: row.created_at
  };
}

export async function requireAuth(req, res, next) {
  const header = req.headers.authorization || '';
  if (!header.startsWith('Bearer ')) {
    return res.status(401).json({ error: 'Sesión no autorizada. Inicia sesión.' });
  }
  const token = header.slice(7).trim();
  if (!token) {
    return res.status(401).json({ error: 'Token de sesión requerido.' });
  }

  let userId;
  try {
    userId = verifyAccessToken(token);
  } catch {
    return res.status(401).json({ error: 'Tu sesión expiró o no es válida.' });
  }

  try {
    const result = await pool.query(
      'SELECT id, username, email, avatar_url, preferred_audio, created_at FROM users WHERE id = $1 LIMIT 1',
      [userId]
    );
    if (result.rowCount === 0) {
      return res.status(401).json({ error: 'Cuenta no encontrada.' });
    }
    req.authUser = result.rows[0];
    return next();
  } catch (err) {
    console.error('[Lixdora Auth] Error verificando usuario:', err);
    return res.status(500).json({ error: 'Error interno al verificar la sesión.' });
  }
}
