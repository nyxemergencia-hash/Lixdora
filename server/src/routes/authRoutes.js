import crypto from 'node:crypto';
import express from 'express';
import { pool } from '../db.js';
import {
  ACCESS_TOKEN_TTL_SEC,
  REFRESH_TOKEN_TTL_DAYS,
  dummyVerify,
  generateRefreshToken,
  generateResetCode,
  hashPassword,
  requireAuth,
  sanitizeUser,
  sha256Hex,
  signAccessToken,
  verifyPassword
} from '../auth.js';
import { sendPasswordResetEmail } from '../mailer.js';

const router = express.Router();

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;

function normalizeEmail(raw) {
  return typeof raw === 'string' ? raw.trim().toLowerCase() : '';
}

function normalizeUsername(raw) {
  return typeof raw === 'string' ? raw.trim().replace(/\s+/g, ' ') : '';
}

async function createRefreshSession(client, userId) {
  const rawToken = generateRefreshToken();
  const tokenHash = sha256Hex(rawToken);
  const sessionId = crypto.randomUUID();
  const expiresAt = new Date(Date.now() + REFRESH_TOKEN_TTL_DAYS * 24 * 60 * 60 * 1000);

  await client.query(
    `INSERT INTO refresh_sessions (id, user_id, token_hash, expires_at)
     VALUES ($1, $2, $3, $4)`,
    [sessionId, userId, tokenHash, expiresAt]
  );

  return rawToken;
}

// POST /api/auth/register
router.post('/register', async (req, res) => {
  const username = normalizeUsername(req.body?.username);
  const email = normalizeEmail(req.body?.email);
  const password = typeof req.body?.password === 'string' ? req.body.password : '';

  if (username.length < 2 || username.length > 40) {
    return res.status(400).json({ error: 'El nombre de usuario debe tener entre 2 y 40 caracteres.' });
  }
  if (!EMAIL_REGEX.test(email) || email.length > 255) {
    return res.status(400).json({ error: 'Ingresa un correo electrónico válido.' });
  }
  if (password.length < 8 || password.length > 128) {
    return res.status(400).json({ error: 'La contraseña debe tener al menos 8 caracteres.' });
  }

  const client = await pool.connect();
  try {
    await client.query('BEGIN');

    const existing = await client.query(
      'SELECT id FROM users WHERE email = $1 LIMIT 1',
      [email]
    );
    if (existing.rowCount > 0) {
      await client.query('ROLLBACK');
      return res.status(409).json({ error: 'Ya existe una cuenta registrada con este correo.' });
    }

    const userId = crypto.randomUUID();
    const passwordHash = await hashPassword(password);

    const insertUser = await client.query(
      `INSERT INTO users (id, username, email, password_hash)
       VALUES ($1, $2, $3, $4)
       RETURNING id, username, email, avatar_url, preferred_audio, created_at`,
      [userId, username, email, passwordHash]
    );

    const refreshToken = await createRefreshSession(client, userId);
    await client.query('COMMIT');

    const accessToken = signAccessToken(userId);
    return res.status(201).json({
      accessToken,
      refreshToken,
      expiresIn: ACCESS_TOKEN_TTL_SEC,
      user: sanitizeUser(insertUser.rows[0])
    });
  } catch (err) {
    await client.query('ROLLBACK').catch(() => {});
    if (err?.code === '23505') {
      return res.status(409).json({ error: 'Ya existe una cuenta registrada con este correo.' });
    }
    console.error('[Lixdora Auth] Error en /register:', err);
    return res.status(500).json({ error: 'No se pudo completar el registro. Intenta nuevamente.' });
  } finally {
    client.release();
  }
});

// POST /api/auth/login
router.post('/login', async (req, res) => {
  const email = normalizeEmail(req.body?.email);
  const password = typeof req.body?.password === 'string' ? req.body.password : '';

  if (!EMAIL_REGEX.test(email) || password.length === 0) {
    return res.status(400).json({ error: 'Ingresa tu correo y contraseña.' });
  }

  try {
    const result = await pool.query(
      `SELECT id, username, email, password_hash, avatar_url, preferred_audio, created_at
       FROM users
       WHERE email = $1
       LIMIT 1`,
      [email]
    );

    if (result.rowCount === 0) {
      await dummyVerify();
      return res.status(401).json({ error: 'Correo o contraseña incorrectos.' });
    }

    const userRow = result.rows[0];
    const valid = await verifyPassword(userRow.password_hash, password);
    if (!valid) {
      return res.status(401).json({ error: 'Correo o contraseña incorrectos.' });
    }

    const refreshToken = await createRefreshSession(pool, userRow.id);
    const accessToken = signAccessToken(userRow.id);

    return res.json({
      accessToken,
      refreshToken,
      expiresIn: ACCESS_TOKEN_TTL_SEC,
      user: sanitizeUser(userRow)
    });
  } catch (err) {
    console.error('[Lixdora Auth] Error en /login:', err);
    return res.status(500).json({ error: 'Error al iniciar sesión. Intenta más tarde.' });
  }
});

// POST /api/auth/refresh
router.post('/refresh', async (req, res) => {
  const rawToken = typeof req.body?.refreshToken === 'string' ? req.body.refreshToken.trim() : '';
  if (!rawToken) {
    return res.status(400).json({ error: 'Token de actualización requerido.' });
  }

  const tokenHash = sha256Hex(rawToken);
  const client = await pool.connect();
  try {
    await client.query('BEGIN');

    const sessionRes = await client.query(
      `DELETE FROM refresh_sessions
       WHERE token_hash = $1 AND expires_at > NOW()
       RETURNING user_id`,
      [tokenHash]
    );

    if (sessionRes.rowCount === 0) {
      await client.query('ROLLBACK');
      return res.status(401).json({ error: 'Tu sesión expiró. Inicia sesión nuevamente.' });
    }

    const userId = sessionRes.rows[0].user_id;
    const userRes = await client.query(
      'SELECT id, username, email, avatar_url, preferred_audio, created_at FROM users WHERE id = $1 LIMIT 1',
      [userId]
    );

    if (userRes.rowCount === 0) {
      await client.query('ROLLBACK');
      return res.status(401).json({ error: 'Cuenta no encontrada.' });
    }

    const newRefreshToken = await createRefreshSession(client, userId);
    await client.query('COMMIT');

    const newAccessToken = signAccessToken(userId);
    return res.json({
      accessToken: newAccessToken,
      refreshToken: newRefreshToken,
      expiresIn: ACCESS_TOKEN_TTL_SEC,
      user: sanitizeUser(userRes.rows[0])
    });
  } catch (err) {
    await client.query('ROLLBACK').catch(() => {});
    console.error('[Lixdora Auth] Error en /refresh:', err);
    return res.status(500).json({ error: 'No se pudo renovar la sesión.' });
  } finally {
    client.release();
  }
});

// POST /api/auth/logout
router.post('/logout', async (req, res) => {
  const rawToken = typeof req.body?.refreshToken === 'string' ? req.body.refreshToken.trim() : '';
  if (rawToken) {
    const tokenHash = sha256Hex(rawToken);
    await pool.query('DELETE FROM refresh_sessions WHERE token_hash = $1', [tokenHash]).catch(() => {});
  }
  return res.json({ ok: true });
});

// POST /api/auth/forgot-password
router.post('/forgot-password', async (req, res) => {
  const email = normalizeEmail(req.body?.email);
  if (!EMAIL_REGEX.test(email)) {
    return res.status(400).json({ error: 'Ingresa un correo electrónico válido.' });
  }

  const genericMessage =
    'Si el correo está registrado en Lixdora, recibirás un código de recuperación de 6 dígitos.';

  try {
    const userRes = await pool.query(
      'SELECT id, username, email FROM users WHERE email = $1 LIMIT 1',
      [email]
    );
    if (userRes.rowCount === 0) {
      return res.json({ ok: true, message: genericMessage });
    }

    const user = userRes.rows[0];
    const code = generateResetCode();
    const codeHash = sha256Hex(code);
    const expiresAt = new Date(Date.now() + 15 * 60 * 1000); // 15 minutos

    await pool.query(
      'DELETE FROM password_reset_tokens WHERE user_id = $1 AND used_at IS NULL',
      [user.id]
    );
    await pool.query(
      `INSERT INTO password_reset_tokens (id, user_id, code_hash, expires_at)
       VALUES ($1, $2, $3, $4)`,
      [crypto.randomUUID(), user.id, codeHash, expiresAt]
    );

    await sendPasswordResetEmail({
      toEmail: user.email,
      username: user.username,
      code
    });

    return res.json({ ok: true, message: genericMessage });
  } catch (err) {
    console.error('[Lixdora Auth] Error en /forgot-password:', err);
    return res.status(500).json({ error: 'No se pudo procesar la solicitud de recuperación.' });
  }
});

// POST /api/auth/reset-password
router.post('/reset-password', async (req, res) => {
  const email = normalizeEmail(req.body?.email);
  const code = typeof req.body?.code === 'string' ? req.body.code.trim() : '';
  const newPassword = typeof req.body?.newPassword === 'string' ? req.body.newPassword : '';

  if (!EMAIL_REGEX.test(email)) {
    return res.status(400).json({ error: 'Ingresa un correo electrónico válido.' });
  }
  if (!/^\d{6}$/.test(code)) {
    return res.status(400).json({ error: 'El código debe tener 6 dígitos.' });
  }
  if (newPassword.length < 8 || newPassword.length > 128) {
    return res.status(400).json({ error: 'La nueva contraseña debe tener al menos 8 caracteres.' });
  }

  const client = await pool.connect();
  try {
    await client.query('BEGIN');

    const userRes = await client.query(
      'SELECT id FROM users WHERE email = $1 LIMIT 1',
      [email]
    );
    if (userRes.rowCount === 0) {
      await client.query('ROLLBACK');
      return res.status(400).json({ error: 'Código inválido o expirado.' });
    }

    const userId = userRes.rows[0].id;
    const tokenRes = await client.query(
      `SELECT id, code_hash, attempts
       FROM password_reset_tokens
       WHERE user_id = $1 AND used_at IS NULL AND expires_at > NOW()
       ORDER BY created_at DESC
       LIMIT 1
       FOR UPDATE`,
      [userId]
    );

    if (tokenRes.rowCount === 0) {
      await client.query('ROLLBACK');
      return res.status(400).json({ error: 'Código inválido o expirado. Solicita uno nuevo.' });
    }

    const tokenRow = tokenRes.rows[0];
    if (tokenRow.attempts >= 5) {
      await client.query('ROLLBACK');
      return res.status(429).json({ error: 'Demasiados intentos fallidos. Solicita un nuevo código.' });
    }

    const submittedHash = sha256Hex(code);
    const match = crypto.timingSafeEqual(
      Buffer.from(submittedHash, 'hex'),
      Buffer.from(tokenRow.code_hash, 'hex')
    );

    if (!match) {
      await client.query(
        'UPDATE password_reset_tokens SET attempts = attempts + 1 WHERE id = $1',
        [tokenRow.id]
      );
      await client.query('COMMIT');
      return res.status(400).json({ error: 'El código ingresado no es correcto.' });
    }

    const newHash = await hashPassword(newPassword);
    await client.query(
      'UPDATE users SET password_hash = $1, updated_at = NOW() WHERE id = $2',
      [newHash, userId]
    );
    await client.query(
      'UPDATE password_reset_tokens SET used_at = NOW() WHERE id = $1',
      [tokenRow.id]
    );
    // Revocar todas las sesiones activas tras cambiar contraseña
    await client.query('DELETE FROM refresh_sessions WHERE user_id = $1', [userId]);

    await client.query('COMMIT');
    return res.json({
      ok: true,
      message: 'Contraseña actualizada correctamente. Ya puedes iniciar sesión.'
    });
  } catch (err) {
    await client.query('ROLLBACK').catch(() => {});
    console.error('[Lixdora Auth] Error en /reset-password:', err);
    return res.status(500).json({ error: 'No se pudo restablecer la contraseña.' });
  } finally {
    client.release();
  }
});

// GET /api/auth/me
router.get('/me', requireAuth, (req, res) => {
  return res.json({ user: sanitizeUser(req.authUser) });
});

export default router;
