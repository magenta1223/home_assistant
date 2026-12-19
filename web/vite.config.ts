import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';

// `npm run dev` serves this app itself and sends the API, the icons, the manifest and the service worker to the server
// running locally.
export default defineConfig({
  plugins: [vue()],
  build: { assetsDir: 'app' },
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
      '/assets': 'http://localhost:8080',
      '/manifest.json': 'http://localhost:8080',
      '/sw.js': 'http://localhost:8080',
    },
  },
});
