import http from 'node:http';
import { DatabaseSync } from 'node:sqlite';
import { scrypt, randomBytes, timingSafeEqual, createHash } from 'node:crypto';
import { promisify } from 'node:util';
import { mkdir, readFile, stat } from 'node:fs/promises';
import { createReadStream } from 'node:fs';
import { resolve, dirname, basename } from 'node:path';
import { fileURLToPath } from 'node:url';

const derive = promisify(scrypt);
const here = dirname(fileURLToPath(import.meta.url));
const digest = value => createHash('sha256').update(value).digest('hex');
const USER = /^[a-zA-Z0-9_]{3,16}$/;
const MOD = /^[a-zA-Z0-9._-]+\.jar$/;
const TTL = 24 * 60 * 60 * 1000;
const mime = { '/': 'text/html; charset=utf-8', '/index.html': 'text/html; charset=utf-8',
  '/style.css': 'text/css; charset=utf-8', '/app.js': 'text/javascript; charset=utf-8' };

export function validManifest(m) {
  return m && typeof m.version === 'string' && m.version.length > 0 && m.gameVersion === '26.2'
    && Array.isArray(m.files) && m.files.length > 0 && m.files.length <= 128
    && new Set(m.files.map(f => String(f?.name).toLowerCase())).size === m.files.length
    && m.files.every(f => f && typeof f.name === 'string' && MOD.test(f.name) && f.name.length <= 100 &&
      typeof f.sha256 === 'string' && /^[a-f0-9]{64}$/.test(f.sha256) &&
      Number.isSafeInteger(f.size) && f.size > 0 && f.size <= 256 * 1024 * 1024);
}
function json(res, code, obj) {
  res.writeHead(code, {'Content-Type':'application/json; charset=utf-8'});
  res.end(JSON.stringify(obj));
}
async function readJson(req) {
  if (!String(req.headers['content-type']).startsWith('application/json')) throw new Error('type');
  let n = 0, chunks = [];
  for await (const chunk of req) {
    n += chunk.length;
    if (n > 8192) throw new Error('size');
    chunks.push(chunk);
  }
  return JSON.parse(Buffer.concat(chunks).toString('utf8'));
}
export async function createService({ dataDir = resolve(here,'data'), releasePath = resolve(here,'release.json'),
  assetsDir = resolve(here,'assets'), preview = false } = {}) {
  await mkdir(dataDir, {recursive:true, mode:0o700});
  const db = new DatabaseSync(resolve(dataDir,'accounts.sqlite'));
  db.exec(`PRAGMA journal_mode=WAL;
    CREATE TABLE IF NOT EXISTS accounts (username TEXT PRIMARY KEY COLLATE NOCASE, salt TEXT NOT NULL, hash TEXT NOT NULL);
    CREATE TABLE IF NOT EXISTS sessions (token_hash TEXT PRIMARY KEY, username TEXT NOT NULL, expires INTEGER NOT NULL);
    CREATE INDEX IF NOT EXISTS sessions_expiry ON sessions(expires);`);
  const attempts = new Map();
  const dummySalt = randomBytes(16).toString('hex');
  let inflight = 0;
  const allowed = ip => {
    const now = Date.now();
    for (const [key, v] of attempts) if (v.until <= now) attempts.delete(key);
    if (!attempts.has(ip) && attempts.size >= 4096) return false;
    const v = attempts.get(ip) || { count:0, until:now+60_000 };
    if (++v.count > 10) return false;
    attempts.set(ip,v); return true;
  };
  const getManifest = async () => {
    try { const m = JSON.parse(await readFile(releasePath,'utf8')); return validManifest(m) ? m : null; }
    catch { return null; }
  };
  const service = http.createServer(async (req,res) => {
    res.setHeader('Cache-Control','no-store');
    res.setHeader('X-Content-Type-Options','nosniff');
    res.setHeader('Referrer-Policy','no-referrer');
    res.setHeader('Content-Security-Policy',"default-src 'self'; script-src 'self'; style-src 'self'; connect-src 'self'; frame-ancestors 'none'; object-src 'none'; base-uri 'none'");
    if (!/^(127\.0\.0\.1|localhost|\[::1\])(:[0-9]+)?$/i.test(req.headers.host || '')) return json(res,403,{error:'Недопустимый адрес сервиса.'});
    const method = req.method;
    let path;
    try { path = new URL(req.url,'http://localhost').pathname; } catch { return json(res,400,{error:'Некорректный адрес.'}); }
    if (method==='GET' && preview && Object.hasOwn(mime,path)) {
      try {
        const b = await readFile(resolve(here,'../ui',path === '/' ? 'index.html' : basename(path)));
        res.writeHead(200,{'Content-Type':mime[path]}); return res.end(b);
      } catch { return json(res,404,{error:'Файл не найден.'}); }
    }
    if (method==='GET' && path==='/api/manifest') {
      const m = await getManifest();
      return m ? json(res,200,m) : json(res,503,{error:'Сборка CSC ещё не опубликована.'});
    }
    if (method==='GET' && path.startsWith('/assets/')) {
      const name = path.slice(8), m = await getManifest();
      const f = m?.files.find(x => x.name === name);
      if (!f) return json(res,404,{error:'Файл не найден.'});
      try {
        const full = resolve(assetsDir,name);
        const info = await stat(full);
        if (!info.isFile() || info.size !== f.size) return json(res,503,{error:'Размер файла не совпадает.'});
        res.writeHead(200,{'Content-Type':'application/java-archive','Content-Length':info.size});
        const stream = createReadStream(full);
        stream.on('error',()=>res.destroy());
        res.on('close',()=>stream.destroy());
        return stream.pipe(res);
      } catch { return json(res,404,{error:'Файл не найден.'}); }
    }
    if (method==='POST' && ['/api/register','/api/login'].includes(path)) {
      if (!allowed(req.socket.remoteAddress || 'local') || inflight >= 4) return json(res,429,{error:'Слишком много попыток. Подожди минуту.'});
      let body;
      try { body = await readJson(req); } catch { return json(res,400,{error:'Некорректный запрос.'}); }
      const {username,password} = body || {};
      if (typeof username !== 'string' || !USER.test(username) || typeof password !== 'string' ||
        password.length < 12 || password.length > 128) return json(res,400,{error:'Ник: 3–16 латинских символов, цифры или _. Пароль: 12–128 символов.'});
      if (inflight >= 4) return json(res,429,{error:'Слишком много попыток. Подожди минуту.'});
      inflight++;
      try {
        let row = db.prepare('SELECT * FROM accounts WHERE username=?').get(username);
        if (path==='/api/register') {
          if (row) return json(res,409,{error:'Этот ник уже занят.'});
          const salt = randomBytes(16).toString('hex');
          const hash = (await derive(password,salt,64)).toString('hex');
          try { db.prepare('INSERT INTO accounts VALUES(?,?,?)').run(username,salt,hash); }
          catch(e) { if (String(e.code).startsWith('ERR_SQLITE') && db.prepare('SELECT 1 FROM accounts WHERE username=?').get(username)) return json(res,409,{error:'Этот ник уже занят.'}); throw e; }
          row = {username,salt,hash};
        } else {
          const hash = await derive(password,row?.salt || dummySalt,64);
          if (!row || !timingSafeEqual(hash,Buffer.from(row.hash,'hex'))) return json(res,401,{error:'Неверный ник или пароль.'});
        }
        const token = randomBytes(32).toString('base64url');
        db.prepare('DELETE FROM sessions WHERE expires <= ?').run(Date.now());
        db.prepare('INSERT INTO sessions VALUES(?,?,?)').run(digest(token),row.username,Date.now()+TTL);
        return json(res,200,{username:row.username,token});
      } catch { return json(res,500,{error:'Ошибка сервиса аккаунтов.'}); }
      finally { inflight--; }
    }
    if ((method==='GET' && path==='/api/me') || (method==='POST' && path==='/api/logout')) {
      const token = String(req.headers.authorization||'').match(/^Bearer ([A-Za-z0-9_-]{43})$/)?.[1];
      const key = token && digest(token);
      const session = key && db.prepare('SELECT username, expires FROM sessions WHERE token_hash=?').get(key);
      if (!session || session.expires <= Date.now()) return json(res,401,{error:'Сессия истекла.'});
      if (method==='POST') db.prepare('DELETE FROM sessions WHERE token_hash=?').run(key);
      return json(res,200,{username:session.username});
    }
    json(res,404,{error:'Не найдено.'});
  });
  service.requestTimeout = 15_000;
  service.headersTimeout = 10_000;
  service.on('close',()=>db.close());
  return service;
}
if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const service = await createService({ preview:true });
  const port = Number(process.env.PORT || 8765);
  service.listen(port,'127.0.0.1',()=>console.log(`Viransky dev service: http://127.0.0.1:${service.address().port}`));
}
