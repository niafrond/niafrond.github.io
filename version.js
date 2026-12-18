export const SITE_SEMVER = {
  major: 3,
  minor: 52,
  patch: 0,
  prerelease: '',
  buildDate: '2026-12-18T13:55:18.997Z',
};

export function getVersion() {
  const { major, minor, patch, prerelease } = SITE_SEMVER;
  const base = `${major}.${minor}.${patch}`;
  return prerelease ? `${base}-${prerelease}` : base;
}

export function getBuildDate() {
  return SITE_SEMVER.buildDate || '';
}
