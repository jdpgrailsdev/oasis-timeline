// setupTests.js
import '@testing-library/jest-dom/vitest';
import {TextEncoder, TextDecoder} from 'util';

global.TextEncoder = TextEncoder;
global.TextDecoder = TextDecoder;
globalThis.fail = (message) => {
  throw new Error(message);
};