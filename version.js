export const SITE_SEMVER = {
  major: 4,
  minor: 10,
  patch: 1,
  prerelease: '',
  buildDate: '2026-12-21T18:19:24.910Z',
};

export function getVersion() {
  const { major, minor, patch, prerelease } = SITE_SEMVER;
  const base = `${major}.${minor}.${patch}`;
  return prerelease ? `${base}-${prerelease}` : base;
}

export function getBuildDate() {
  return SITE_SEMVER.buildDate || '';
}
