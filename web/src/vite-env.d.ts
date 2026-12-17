/// <reference types="vite/client" />
/// <reference types="vitest/globals" />

declare global {
  function fail(message?: string): never;
}

export {};