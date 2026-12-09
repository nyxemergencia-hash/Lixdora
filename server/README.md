# Servidor de Autenticación Lixdora (Node.js + Express + PostgreSQL + Argon2id)

Backend ligero y compatible con **Lixdora Android** y **Lixdora Web**. Protege las contraseñas con **Argon2id**, usa tokens de acceso JWT + sesiones de actualización rotativas en PostgreSQL, y aísla cada cuenta por usuario.

---

## 1. Requisitos previos en tu servidor

- **Node.js 20+** (`node -v`)
- **PostgreSQL 14+** (`psql --version`)

---

## 2. Crear la base de datos en PostgreSQL

```bash
sudo -u postgres psql
```

Dentro de `psql`, ejecuta:

```sql
CREATE USER lixdora WITH PASSWORD 'tu_clave_segura_aqui';
CREATE DATABASE lixdora OWNER lixdora;
\q
```

*(Opcional)* Si deseas crear las tablas manualmente antes de iniciar, puedes ejecutar:

```bash
psql -U lixdora -d lixdora -f schema.sql
```

*(El servidor también crea las tablas automáticamente al arrancar si aún no existen.)*

---

## 3. Configurar variables de entorno

```bash
cd server
cp .env.example .env
```

Edita `.env` con tus datos reales:

```env
PORT=3000
DATABASE_URL=postgres://lixdora:tu_clave_segura_aqui@localhost:5432/lixdora
PG_SSL=false
ALLOWED_ORIGINS=http://localhost:5173,https://tu-web.com
PUBLIC_BASE_URL=https://api.tu-dominio.com

# Opcional: para enviar el código de recuperación por correo real
SMTP_HOST=smtp.tu-proveedor.com
SMTP_PORT=587
SMTP_USER=tu-correo@tu-dominio.com
SMTP_PASS=tu_clave_smtp
SMTP_FROM=no-reply@tu-dominio.com
```

Para producción también se recomienda definir una clave fija para tokens JWT en `.env`:

```env
JWT_SECRET=genera_una_cadena_larga_aleatoria_de_64_caracteres
```

*(Si no configuras SMTP todavía, el servidor imprimirá el código temporal de 6 dígitos en la consola del servidor para pruebas locales.)*

---

## 4. Instalar dependencias y ejecutar

```bash
cd server
npm install
npm start
```

Para desarrollo con recarga automática:

```bash
npm run dev
```

Verifica que funcione abriendo:

```text
http://localhost:3000/health
```

Debe responder:

```json
{"status":"ok","service":"lixdora-auth"}
```

---

## 5. Conectar tu app Android y tu página web

- **En Android (`Lixdora`)**:
  - Por defecto apunta a `http://10.0.2.2:3000` (emulador conectado a tu PC) o al valor de `LIXDORA_API_BASE_URL` en `.env` al compilar el APK.
  - Además, directamente en la pantalla de **Iniciar sesión** de Lixdora puedes tocar **"Servidor propio"** para cambiar la URL a tu servidor real (por ejemplo `https://api.tu-dominio.com` o `http://192.168.1.X:3000`) sin recompilar la app.
- **En Web**:
  - Agrega el dominio de tu web en `ALLOWED_ORIGINS` dentro de `.env` y envía `Authorization: Bearer <accessToken>` en cada petición a `/api/auth/me` y `/api/profile`.

---

## 6. Endpoints disponibles

| Método | Ruta | Descripción |
|---|---|---|
| `POST` | `/api/auth/register` | Registro con `username`, `email`, `password` (Argon2id) |
| `POST` | `/api/auth/login` | Inicio de sesión con `email` y `password` |
| `POST` | `/api/auth/refresh` | Renueva el token de acceso y rota `refreshToken` |
| `POST` | `/api/auth/logout` | Revoca la sesión en PostgreSQL |
| `POST` | `/api/auth/forgot-password` | Envía código de recuperación de 6 dígitos |
| `POST` | `/api/auth/reset-password` | Verifica el código y guarda nueva contraseña Argon2id |
| `GET` | `/api/auth/me` | Devuelve el usuario autenticado |
| `GET` | `/api/profile` | Lee el perfil del usuario autenticado |
| `PUT` | `/api/profile` | Actualiza nombre, avatar y preferencia de audio |
| `POST` | `/api/profile/avatar` | Sube foto JPG/PNG/WEBP validada (máx. 350 KB) |
