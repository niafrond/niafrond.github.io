import { stageAssets } from './lib/assets.mjs';
export default async function setup() {
  const { files, include, exclude } = stageAssets();
  console.log(`[webhosts] assets simulés : ${files.length} fichiers (include ${include.join(' ')} ; exclude ${exclude.join(' ')})`);
}
