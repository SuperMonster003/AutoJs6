#!/usr/bin/env node
import fs, { readFileSync as read } from 'fs';
import * as path from 'path';
export const k = 1;
export default class Main { run() { return read(path.join('a', 'b')); } }
export * from './other.js';
export { k as key };
const meta = import.meta.url;
const lazy = await import('./lazy.js');
