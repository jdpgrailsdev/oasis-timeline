import {defineConfig} from "vitest/config";
import react from "@vitejs/plugin-react";
import {fileURLToPath} from "node:url";

export default defineConfig({
  resolve: {
    alias: {
      "react-router-hash-link": fileURLToPath(
        new URL("./node_modules/react-router-hash-link/dist/react-router-hash-link.esm.js", import.meta.url),
      ),
    },
  },
  plugins: [
    react({include: /\.[jt]sx?$/}),
    {
      name: "react-router-hash-link-router-7-compat",
      enforce: "pre",
      transform(code, id) {
        if (id.includes("react-router-hash-link/dist/react-router-hash-link.esm.js")) {
          return code.replace("from 'react-router-dom';", "from 'react-router';");
        }
      },
    },
  ],
  build: {
    outDir: "build",
    emptyOutDir: true,
  },
  test: {
    environment: "jsdom",
    globals: true,
    setupFiles: "./src/setupTests.js",
  },
});
