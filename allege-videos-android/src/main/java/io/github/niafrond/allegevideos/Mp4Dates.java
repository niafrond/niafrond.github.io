package io.github.niafrond.allegevideos;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * Réécrit les dates de création d'un MP4 (mvhd, tkhd, mdhd). Sans cela, la
 * copie compressée serait datée du jour de la compression et changerait de
 * place dans la galerie.
 */
final class Mp4Dates {
    /** Secondes entre 1904 (origine MP4) et 1970. */
    private static final long EPOCH_1904 = 2082844800L;

    private Mp4Dates() {}

    static void set(File file, long epochMs) throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(file, "rw")) {
            walk(f, 0, f.length(), epochMs / 1000 + EPOCH_1904);
        }
    }

    private static void walk(RandomAccessFile f, long pos, long end, long seconds) throws IOException {
        while (pos + 8 <= end) {
            f.seek(pos);
            long size = f.readInt() & 0xffffffffL;
            int type = f.readInt();
            long body = pos + 8;
            if (size == 1) {
                size = f.readLong();
                body += 8;
            } else if (size == 0) {
                size = end - pos;
            }
            if (size < body - pos || pos + size > end) return;

            switch (type) {
                case 0x6d6f6f76: // moov
                case 0x7472616b: // trak
                case 0x6d646961: // mdia
                    walk(f, body, pos + size, seconds);
                    break;
                case 0x6d766864: // mvhd
                case 0x746b6864: // tkhd
                case 0x6d646864: // mdhd
                    f.seek(body);
                    int version = f.readUnsignedByte();
                    f.seek(body + 4);
                    if (version == 1) {
                        f.writeLong(seconds);
                        f.writeLong(seconds);
                    } else {
                        f.writeInt((int) seconds);
                        f.writeInt((int) seconds);
                    }
                    break;
                default:
                    break;
            }
            pos += size;
        }
    }
}
