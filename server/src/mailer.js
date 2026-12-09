import nodemailer from 'nodemailer';

function createTransportIfConfigured() {
  const host = process.env.SMTP_HOST?.trim();
  const user = process.env.SMTP_USER?.trim();
  const pass = process.env.SMTP_PASS?.trim();
  const port = Number(process.env.SMTP_PORT || '587');

  if (!host || !user || !pass) {
    return null;
  }

  return nodemailer.createTransport({
    host,
    port,
    secure: port === 465,
    auth: { user, pass }
  });
}

export async function sendPasswordResetEmail({ toEmail, username, code }) {
  const transporter = createTransportIfConfigured();
  if (!transporter) {
    console.info(
      `[Lixdora Reset] SMTP no configurado. Código temporal de recuperación generado para ${toEmail}: ${code} (expira en 15 min)`
    );
    return false;
  }

  const from = process.env.SMTP_FROM?.trim() || 'no-reply@lixdora.local';
  await transporter.sendMail({
    from: `"Lixdora" <${from}>`,
    to: toEmail,
    subject: 'Recupera tu contraseña de Lixdora',
    text: `Hola ${username},\n\nTu código de recuperación de contraseña para Lixdora es: ${code}\n\nEste código vence en 15 minutos y solo puede usarse una vez. Si no solicitaste este cambio, ignora este mensaje.\n`,
    html: `
      <div style="font-family:sans-serif;background:#09060E;color:#F6F0FF;padding:24px;border-radius:12px;">
        <h2 style="color:#C084FC;margin-top:0;">Lixdora • Recuperación de contraseña</h2>
        <p>Hola <strong>${escapeHtml(username)}</strong>,</p>
        <p>Usa este código en la aplicación para elegir una nueva contraseña:</p>
        <div style="font-size:28px;font-weight:bold;letter-spacing:6px;background:#1A1328;border:1px solid #A855F7;display:inline-block;padding:12px 20px;border-radius:10px;color:#FFFFFF;">
          ${escapeHtml(code)}
        </div>
        <p style="color:#B7A6D1;margin-top:16px;">Expira en 15 minutos. Si no fuiste tú, puedes ignorar este correo.</p>
      </div>
    `
  });
  return true;
}

function escapeHtml(raw) {
  return String(raw)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}
