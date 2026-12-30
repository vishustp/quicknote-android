# QuickNote AI Proxy (Cloudflare Worker)

A free, zero-secret-in-APK proxy that calls Google Gemini to extract multilingual to-do items from QuickNote notes (English, Hindi/Hinglish, Bengali/Bangla, Odia, Tamil, Telugu, Marathi, and mixed voice notes).

## 3-Step Free Deploy

1. **Get a free Gemini API key** from [Google AI Studio](https://aistudio.google.com/apikey).
2. **Deploy the Worker:**
   ```bash
   cd proxy
   npx wrangler login
   npx wrangler secret put GEMINI_API_KEY
   npx wrangler deploy
   ```
3. **Paste your Worker URL into QuickNote:**
   - Open QuickNote → tap the **Settings (gear)** icon → paste your Worker URL (e.g. `https://quicknote-ai-proxy.<your-subdomain>.workers.dev`) → **Save**.

## Test your proxy
```bash
curl -X POST https://quicknote-ai-proxy.<your-subdomain>.workers.dev/extract-tasks \
  -H "Content-Type: application/json" \
  -d '{"text":"kal subah doodh lana hai aur Rahul ko 5pm call karna hai"}'
```
