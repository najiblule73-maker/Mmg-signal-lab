const express = require('express');
const Database = require('better-sqlite3');
const crypto = require('crypto');

const app = express();
const db = new Database(process.env.DB_PATH || 'signals.db');
db.exec(`CREATE TABLE IF NOT EXISTS signals (
  id INTEGER PRIMARY KEY AUTOINCREMENT, created_at TEXT NOT NULL,
  signal TEXT NOT NULL, confidence REAL NOT NULL, summary TEXT NOT NULL
)`);
app.get('/health', (_, res) => res.json({ ok: true, service: 'MMG Signal Lab API' }));

// Configure an OpenAI-compatible vision endpoint and model on the hosting provider.
// Keep the API key on the server; never put it in the Android app.
app.post('/analyze', express.raw({ type: 'image/jpeg', limit: '8mb' }), async (req, res) => {
  if (!req.body || !req.body.length) return res.status(400).json({ error: 'JPEG image required' });
  const { AI_BASE_URL, AI_API_KEY, AI_MODEL } = process.env;
  if (!AI_BASE_URL || !AI_API_KEY || !AI_MODEL)
    return res.status(503).json({ error: 'Cloud AI is not configured. Set AI_BASE_URL, AI_API_KEY and AI_MODEL.' });

  try {
    const dataUrl = 'data:image/jpeg;base64,' + req.body.toString('base64');
    const response = await fetch(AI_BASE_URL.replace(/\/$/, '') + '/chat/completions', {
      method: 'POST',
      headers: { 'Authorization': `Bearer ${AI_API_KEY}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({
        model: AI_MODEL,
        temperature: 0.2,
        messages: [{ role: 'user', content: [
          { type: 'text', text: 'Analyze this visible market chart only. Return concise JSON with signal (BUY, SELL, WAIT), confidence (0-1), summary, observed_trend, key_levels. If chart or timeframe is unclear, use WAIT and explain uncertainty. This is educational analysis, not financial advice.' },
          { type: 'image_url', image_url: { url: dataUrl } }
        ] }]
      })
    });
    const payload = await response.json();
    if (!response.ok) return res.status(502).json({ error: 'AI provider error', detail: payload });
    const raw = payload.choices?.[0]?.message?.content || '';
    let parsed;
    try {
      const cleaned = raw.replace(/^```json\s*/i, '').replace(/```$/, '').trim();
      parsed = JSON.parse(cleaned);
    } catch { parsed = { signal: 'WAIT', confidence: 0, summary: raw, observed_trend: 'Unparsed AI response', key_levels: [] }; }

    const signal = ['BUY', 'SELL', 'WAIT'].includes(parsed.signal) ? parsed.signal : 'WAIT';
    const confidence = Math.max(0, Math.min(1, Number(parsed.confidence) || 0));
    const summary = String(parsed.summary || 'No summary supplied').slice(0, 1500);
    const createdAt = new Date().toISOString();
    const info = db.prepare('INSERT INTO signals(created_at,signal,confidence,summary) VALUES(?,?,?,?)')
      .run(createdAt, signal, confidence, summary);
    res.json({ id: info.lastInsertRowid, created_at: createdAt, signal, confidence, summary,
      observed_trend: parsed.observed_trend || '', key_levels: parsed.key_levels || [] });
  } catch (err) {
    res.status(500).json({ error: 'Analysis failed', message: err.message });
  }
});

app.get('/history', (_, res) => {
  const rows = db.prepare('SELECT * FROM signals ORDER BY id DESC LIMIT 100').all();
  res.json(rows);
});
const port = process.env.PORT || 8080;
app.listen(port, () => console.log(`MMG Signal Lab API listening on ${port}`));
