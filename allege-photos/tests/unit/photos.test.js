import { decode, optimise, Unsupported } from '../../jpeg.js';
import { photoDate } from '../../meta.js';
import { crc32, readZip, writeZip } from '../../zip.js';

// Dégradé 64 × 48, JPEG baseline 4:2:0, EXIF daté du 14/07/2019.
const photo = new Uint8Array(Buffer.from(`
/9j/4AAQSkZJRgABAQAAAQABAAD/4QBIRXhpZgAATU0AKgAAAAgAAYdpAAQAAAABAAAAGgAAAAAAAZADAAIAAAAUAAAALAAAAAAyMDE5OjA3Oj
E0IDEwOjExOjEyAP/bAEMAAwICAwICAwMDAwQDAwQFCAUFBAQFCgcHBggMCgwMCwoLCw0OEhANDhEOCwsQFhARExQVFRUMDxcYFhQYEhQVFP/b
AEMBAwQEBQQFCQUFCRQNCw0UFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFP/AABEIADAAQAMBIgACEQ
EDEQH/xAAfAAABBQEBAQEBAQAAAAAAAAAAAQIDBAUGBwgJCgv/xAC1EAACAQMDAgQDBQUEBAAAAX0BAgMABBEFEiExQQYTUWEHInEUMoGRoQgj
QrHBFVLR8CQzYnKCCQoWFxgZGiUmJygpKjQ1Njc4OTpDREVGR0hJSlNUVVZXWFlaY2RlZmdoaWpzdHV2d3h5eoOEhYaHiImKkpOUlZaXmJmaoq
OkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4eLj5OXm5+jp6vHy8/T19vf4+fr/xAAfAQADAQEBAQEBAQEBAAAAAAAAAQIDBAUG
BwgJCgv/xAC1EQACAQIEBAMEBwUEBAABAncAAQIDEQQFITEGEkFRB2FxEyIygQgUQpGhscEJIzNS8BVictEKFiQ04SXxFxgZGiYnKCkqNTY3OD
k6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqCg4SFhoeIiYqSk5SVlpeYmZqio6Slpqeoqaqys7S1tre4ubrCw8TFxsfIycrS09TV
1tfY2dri4+Tl5ufo6ery8/T19vf4+fr/2gAMAwEAAhEDEQA/APHL/VMZ5r9BfFvikoX+b9a/NHUr4jPNfbfjXXipk+av1LxAxbnUw3/b/wD7af
tnijjnOrg7v/n5/wC2FXxF4x2s3z/rXC33jna5/efrXHeLfFJjZ/n4ry3VvG3lysPM7+tfnlCvdH5Th8TdH0FZeOcuP3n613Ph3xjvZfn/AFr5
D0rxsXlA8z9a9R8JeKTIyfPxTrV7IMRibI+yPCXikuU+evz7sNUzjmvrDwVr5Yx/NXxPpl8Tjmv0Xw/xbhUxP/bn/tx+q+F2OcKuM1/59/8At5
karKea+wPHl4w8zmvj/VYic19gePLNm8zivB485vaYf/t//wBtPnPEzm9thP8At/8A9sPnTx1qboZOa8D8WeJ3tZGO4gA175460x38zArwTxZ4
Xe6kYFSQTX5/Q5j8twzmM8KeKHupVIYkE1734F1N38vk9q8F8KeFntZVAUgA1714F0x08vj0q63MGJc+p9F+A7xj5fNfIOlSnivr7wHZsPL4r5
B0qI/LX6BwHf2mI/7c/wDbj9Q8M+b22K/7c/8AbzY1OxznivtvxroBcyfLXyZqGl5zxX6EeLfCxcv8le14gYTkqYb/ALf/APbD6TxRwThVwd1/
z8/9sPjfxb4WMhf5K8t1bwTvlP7v9K+vPEXg7ezfJ+lcLfeBsuf3f6V+d0aFkflGHw1kfPmleCCko/d/pXqHhLwsY2T5OK7Oy8DbXH7v9K7jw7
4O2Mv7v9KqtQugr4a6LPgrQCnl/LXxLptjjHFfpf4S8LFGT5P0r8+LDS+nFfonh/hOepif+3P/AG4/VvC7BOdXGWX/AD7/APbz/9k=
`, 'base64'));

test('allège un JPEG sans toucher à ses coefficients ni à son EXIF', () => {
  const out = optimise(photo);
  expect(out.length).toBeLessThan(photo.length);
  const a = decode(photo), b = decode(out);
  expect([b.width, b.height, b.progressive]).toEqual([64, 48, true]);
  a.comps.forEach((c, i) => expect(b.comps[i].coef).toEqual(c.coef));
  expect(photoDate(out)).toBe('2019-07-14');
});

test('recopie à l’identique ce qui suit l’image (photo animée)', () => {
  const tail = new Uint8Array(500).map((_, i) => i);
  const joined = new Uint8Array([...photo, ...tail]);
  expect(optimise(joined).slice(-500)).toEqual(tail);
});

test('refuse un fichier tronqué ou d’un autre format', () => {
  expect(() => optimise(photo.slice(0, -40))).toThrow(Unsupported);
  expect(() => optimise(new Uint8Array(100))).toThrow(Unsupported);
});

test('relit les ZIP qu’il écrit', async () => {
  const zip = writeZip([{ name: 'été.jpg', blob: new Blob([photo]), crc: crc32(photo) }]);
  const [entry] = await readZip(zip);
  expect([entry.path, entry.size]).toEqual(['été.jpg', photo.length]);
  expect(new Uint8Array(await (await entry.open()).arrayBuffer())).toEqual(photo);
});
