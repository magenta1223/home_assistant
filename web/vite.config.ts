import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';

// `npm run dev` serves this app itself and sends everything else to the server running locally:
// the API, the shared icons and manifest, and the pages the server still serves as their own documents.
export default defineConfig({
  plugins: [vue()],
  build: { assetsDir: 'app' },
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
      '/assets': 'http://localhost:8080',
      '/manifest.json': 'http://localhost:8080',
      '^/(conversation|finance|todo|family|knowledge)$': 'http://localhost:8080',
    },
  },
});
