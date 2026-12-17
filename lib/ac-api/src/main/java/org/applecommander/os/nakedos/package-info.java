/// NakedOS is the file system used by Super-Mon.
///
/// It uses a 35-track, 16-sector disk (560 sectors) with physical sector
/// ordering. A 560-byte catalog maps each sector on the disk to a file number:
///
/// * The catalog begins at offset `$D0` in track 0, sector 9, and continues
///   through sectors 10 and 11.
/// * The first 12 catalog bytes mark track 0, sectors 0 through 11, as reserved
///   (`$FE`). The boot program is in sector 0; the other sectors contain system
///   data and the catalog.
/// * `$FF` marks a free sector. Other nonzero values identify the file that owns
///   a sector; `$00` is invalid.
///
/// Files are presented with synthesized names of the form `DFxx`, where `xx` is
/// the hexadecimal file number. The boot file (`DF01`) loads at `$1800`; other
/// files are assigned the default load address `$6000`.
///
/// References:
///
/// * [Super-Mon on GitHub](https://github.com/micahcowan/martin-haye-super-mon)
/// * [Original Super-Mon location](https://bitbucket.org/martin.haye/super-mon/src/master/)
package org.applecommander.os.nakedos;