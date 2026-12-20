export const SITE_SEMVER = {
  major: 4,
  minor: 8,
  patch: 1,
  prerelease: '',
  buildDate: '2026-12-20T20:26:02.684Z',
};

export function getVersion() {
  const { major, minor, patch, prerelease } = SITE_SEMVER;
  const base = `${major}.${minor}.${patch}`;
  return prerelease ? `${base}-${prerelease}` : base;
}

export function getBuildDate() {
  return SITE_SEMVER.buildDate || '';
}
