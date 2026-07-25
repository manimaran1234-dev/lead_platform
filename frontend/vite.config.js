import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      }
    }
  },
  build: {
    // Build straight into the Spring Boot static resources folder so the backend
    // can serve the compiled SPA from a single deployed jar.
    outDir: '../src/main/resources/static',
    emptyOutDir: true
  }
})
