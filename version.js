export const SITE_SEMVER = {
  major: 3,
  minor: 50,
  patch: 1,
  prerelease: '',
  buildDate: '2026-12-14T22:43:19.414Z',
};

export function getVersion() {
  const { major, minor, patch, prerelease } = SITE_SEMVER;
  const base = `${major}.${minor}.${patch}`;
  return prerelease ? `${base}-${prerelease}` : base;
}

export function getBuildDate() {
  return SITE_SEMVER.buildDate || '';
}
