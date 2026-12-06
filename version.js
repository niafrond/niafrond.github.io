export const SITE_SEMVER = {
  major: 3,
  minor: 50,
  patch: 0,
  prerelease: '',
  buildDate: '2026-12-06T14:30:55.038Z',
};

export function getVersion() {
  const { major, minor, patch, prerelease } = SITE_SEMVER;
  const base = `${major}.${minor}.${patch}`;
  return prerelease ? `${base}-${prerelease}` : base;
}

export function getBuildDate() {
  return SITE_SEMVER.buildDate || '';
}
