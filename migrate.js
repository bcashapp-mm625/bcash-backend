require('dotenv').config();
const fs = require('fs');
const { Pool } = require('pg');
const pool = new Pool({ connectionString: process.env.DATABASE_URL, ssl: process.env.PGSSL === 'off' ? false : { rejectUnauthorized: false } });
(async () => {
  const sql = fs.readFileSync(__dirname + '/schema.sql', 'utf8');
  await pool.query(sql);
  console.log('schema applied');
  await pool.end();
})().catch(e => { console.error(e); process.exit(1); });
