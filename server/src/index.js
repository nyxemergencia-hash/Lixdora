import 'dotenv/config';
import fs from 'node:fs/promises';
import express from 'express';
import cors from 'cors';
import helmet from 'helmet';
import rateLimit from 'express-rate-limit';
import { initDatabase, pool } from './db.js';
import authRoutes from './routes/authRoutes.js';
import profileRoutes, { UPLOADS_DIR } from './routes/profileRoutes.js';

const app = express();
const PORT = Number(process.env.PORT || 3000);

app.set('trust proxy', 1);

app.use(
  helmet({
    crossOriginResourcePolicy: { policy: 'cross-origin' }
  })
);

const allowedOrigins = (process.env.ALLOWED_ORIGINS || '')
  .split(',')
  .map((o) => o.trim())
  .filter(Boolean);

app.use(
  cors({
    origin(origin, callback) {
      // Permitir apps móviles nativas (sin cabecera Origin) y orígenes web autorizados
      if (!origin || allowedOrigins.includes(origin)) {
        return callback(null, true);
      }
      return callback(new Error('Origen no permitido por CORS'));
    },
    methods: ['GET', 'POST', 'PUT', 'DELETE', 'OPTIONS'],
    allowedHeaders: ['Content-Type', 'Authorization']
  })
);

app.use(express.json({ limit: '600kb' }));

const authLimiter = rateLimit({
  windowMs: 15 * 60 * 1000,
  max: 25,
  standardHeaders: true,
  legacyHeaders: false,
  message: { error: 'Demasiados intentos. Espera unos minutos antes de volver a intentar.' }
});

app.use('/api/auth/login', authLimiter);
app.use('/api/auth/register', authLimiter);
app.use('/api/auth/forgot-password', authLimiter);
app.use('/api/auth/reset-password', authLimiter);

app.get('/health', async (_req, res) => {
  try {
    await pool.query('SELECT 1');
    return res.json({ status: 'ok', service: 'lixdora-auth' });
  } catch {
    return res.status(503).json({ status: 'error', service: 'lixdora-auth' });
  }
});

app.use(
  '/uploads',
  express.static(UPLOADS_DIR, {
    fallthrough: false,
    setHeaders(res) {
      res.setHeader('X-Content-Type-Options', 'nosniff');
      res.setHeader('Cache-Control', 'public, max-age=86400');
    }
  })
);

app.use('/api/auth', authRoutes);
app.use('/api/profile', profileRoutes);

app.use((err, _req, res, _next) => {
  if (err?.message === 'Origen no permitido por CORS') {
    return res.status(403).json({ error: 'Origen no autorizado.' });
  }
  if (err?.type === 'entity.too.large') {
    return res.status(413).json({ error: 'El archivo enviado supera el límite permitido.' });
  }
  console.error('[Lixdora Server] Error no controlado:', err);
  return res.status(500).json({ error: 'Error interno del servidor.' });
});

async function start() {
  await fs.mkdir(UPLOADS_DIR, { recursive: true });
  await initDatabase();
  app.listen(PORT, '0.0.0.0', () => {
    console.log(`[Lixdora Server] Activo en http://0.0.0.0:${PORT}`);
  });
}

start().catch((err) => {
  console.error('[Lixdora Server] No se pudo iniciar:', err);
  process.exit(1);
});
