/* Dependency-free production build for the static web demo. */
import { copyFile, mkdir, rm, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.dirname(fileURLToPath(import.meta.url));
const dist = path.join(root, 'dist');

const files = [
  'index.html',
  'styles.css',
  'app.js',
  'favicon.svg',
  'og-image.svg',
  'robots.txt'
];

await rm(dist, { recursive: true, force: true });
await mkdir(dist, { recursive: true });

for (const file of files) {
  await copyFile(path.join(root, file), path.join(dist, file));
}

await writeFile(
  path.join(dist, 'BUILD_INFO.txt'),
  'ROADGUARD 360 web demo — static production build.\n'
  + 'No backend, no tracking, no emergency actions, no real personal data.\n',
  'utf8'
);

console.log(`Built ${files.length + 1} files into ${dist}`);
