import { execSync } from 'node:child_process';

/** Removes the throwaway database container. */
export default function teardown() {
  try {
    execSync('docker rm -f bhairavi-e2e-db', { stdio: 'ignore' });
  } catch {
    // already gone
  }
}
