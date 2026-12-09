import crypto from 'node:crypto';
import fs from 'node:fs/promises';
import path from 'node:path';
import express from 'express';
import { pool } from '../db.js';
import { requireAuth, sanitizeUser } from '../auth.js';

const router = express.Router();

export const UPLOADS_DIR = path.resolve(process.cwd(), 'uploads');
const MAX_AVATAR_BYTES = 350 * 1024; // 350 KB

function detectImageExtension(buffer) {
  if (buffer.length < 12) return null;
  // JPEG: FF D8 FF
  if (buffer[0] === 0xff && buffer[1] === 0xd8 && buffer[2] === 0xff) {
    return 'jpg';
  }
  // PNG: 89 50 4E 47 0D 0A 1A 0A
  if (
    buffer[0] === 0x89 &&
    buffer[1] === 0x50 &&
    buffer[2] === 0x4e &&
    buffer[3] === 0x47
  ) {
    return 'png';
  }
  // WEBP: RIFF....WEBP
  if (
    buffer.subarray(0, 4).toString('ascii') === 'RIFF' &&
    buffer.subarray(8, 12).toString('ascii') === 'WEBP'
  ) {
    return 'webp';
  }
  return null;
}

function isAllowedAvatarValue(value) {
  if (value === null || value === '') return true;
  if (typeof value !== 'string' || value.length > 500) return false;
  if (value.startsWith('preset:')) return /^preset:[a-z0-9_]{2,40}$/.test(value);
  if (value.startsWith('/uploads/')) return /^\/uploads\/[a-f0-9-]{36}\.(jpg|png|webp)$/.test(value);
  if (value.startsWith('https://') || value.startsWith('http://')) {
    try {
      const parsed = new URL(value);
      return parsed.protocol === 'https:' || parsed.protocol === 'http:';
    } catch {
      return false;
    }
  }
  return false;
}

async function deleteOldLocalUploadIfAny(avatarUrl) {
  if (!avatarUrl || !avatarUrl.startsWith('/uploads/')) return;
  const filename = path.basename(avatarUrl);
  const candidate = path.resolve(UPLOADS_DIR, filename);
  if (!candidate.startsWith(UPLOADS_DIR + path.sep)) return;
  await fs.unlink(candidate).catch(() => {});
}

// GET /api/profile - solo devuelve el perfil del usuario autenticado
router.get('/', requireAuth, (req, res) => {
  return res.json({ user: sanitizeUser(req.authUser) });
});

// PUT /api/profile - actualiza únicamente la cuenta del usuario autenticado
router.put('/', requireAuth, async (req, res) => {
  const username = typeof req.body?.username === 'string'
    ? req.body.username.trim().replace(/\s+/g, ' ')
    : req.authUser.username;

  if (username.length < 2 || username.length > 40) {
    return res.status(400).json({ error: 'El nombre de usuario debe tener entre 2 y 40 caracteres.' });
  }

  const preferredAudio = req.body?.preferredAudio === 'lat' ? 'lat' : 'sub';

  let nextAvatarUrl = req.authUser.avatar_url;
  if (Object.prototype.hasOwnProperty.call(req.body || {}, 'avatarUrl')) {
    const requested = req.body.avatarUrl;
    if (!isAllowedAvatarValue(requested)) {
      return res.status(400).json({ error: 'Formato de foto de perfil no permitido.' });
    }
    nextAvatarUrl = requested || null;
  }

  try {
    const updated = await pool.query(
      `UPDATE users
       SET username = $1, avatar_url = $2, preferred_audio = $3, updated_at = NOW()
       WHERE id = $4
       RETURNING id, username, email, avatar_url, preferred_audio, created_at`,
      [username, nextAvatarUrl, preferredAudio, req.authUser.id]
    );

    if (req.authUser.avatar_url && req.authUser.avatar_url !== nextAvatarUrl) {
      await deleteOldLocalUploadIfAny(req.authUser.avatar_url);
    }

    return res.json({ user: sanitizeUser(updated.rows[0]) });
  } catch (err) {
    console.error('[Lixdora Profile] Error en PUT /api/profile:', err);
    return res.status(500).json({ error: 'No se pudo actualizar el perfil.' });
  }
});

// POST /api/profile/avatar - sube foto de perfil validada para el usuario autenticado
router.post('/avatar', requireAuth, async (req, res) => {
  const rawBase64 = typeof req.body?.imageBase64 === 'string' ? req.body.imageBase64.trim() : '';
  if (!rawBase64) {
    return res.status(400).json({ error: 'Debes enviar una imagen en base64.' });
  }

  const stripped = rawBase64.replace(/^data:image\/[a-zA-Z0-9+.-]+;base64,/, '');
  let buffer;
  try {
    buffer = Buffer.from(stripped, 'base64');
  } catch {
    return res.status(400).json({ error: 'Imagen base64 inválida.' });
  }

  if (!buffer || buffer.length === 0 || buffer.length > MAX_AVATAR_BYTES) {
    return res.status(400).json({ error: 'La imagen debe pesar menos de 350 KB.' });
  }

  const ext = detectImageExtension(buffer);
  if (!ext) {
    return res.status(400).json({ error: 'Solo se permiten imágenes JPG, PNG o WEBP.' });
  }

  try {
    await fs.mkdir(UPLOADS_DIR, { recursive: true });
    const fileName = `${crypto.randomUUID()}.${ext}`;
    const targetPath = path.resolve(UPLOADS_DIR, fileName);
    if (!targetPath.startsWith(UPLOADS_DIR + path.sep)) {
      return res.status(400).json({ error: 'Ruta de archivo inválida.' });
    }

    await fs.writeFile(targetPath, buffer);
    const relativeAvatarUrl = `/uploads/${fileName}`;

    const updated = await pool.query(
      `UPDATE users
       SET avatar_url = $1, updated_at = NOW()
       WHERE id = $2
       RETURNING id, username, email, avatar_url, preferred_audio, created_at`,
      [relativeAvatarUrl, req.authUser.id]
    );

    if (req.authUser.avatar_url && req.authUser.avatar_url !== relativeAvatarUrl) {
      await deleteOldLocalUploadIfAny(req.authUser.avatar_url);
    }

    const baseUrl = (process.env.PUBLIC_BASE_URL || '').trim().replace(/\/+$/, '');
    const publicAvatarUrl = baseUrl ? `${baseUrl}${relativeAvatarUrl}` : relativeAvatarUrl;

    return res.json({
      avatarUrl: publicAvatarUrl,
      relativeAvatarUrl,
      user: sanitizeUser(updated.rows[0])
    });
  } catch (err) {
    console.error('[Lixdora Profile] Error guardando avatar:', err);
    return res.status(500).json({ error: 'No se pudo guardar la fotografía de perfil.' });
  }
});

export default router;
