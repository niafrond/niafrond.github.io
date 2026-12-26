export const SITE_SEMVER = {
  major: 4,
  minor: 12,
  patch: 0,
  prerelease: '',
  buildDate: '2026-12-26T09:54:47.061Z',
};

export function getVersion() {
  const { major, minor, patch, prerelease } = SITE_SEMVER;
  const base = `${major}.${minor}.${patch}`;
  return prerelease ? `${base}-${prerelease}` : base;
}

export function getBuildDate() {
  return SITE_SEMVER.buildDate || '';
}
