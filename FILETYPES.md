# File Type Support by Image Type

Image type is generally listed alphabetically. However, if they can be combined, they are.

Note that the generic "binary" type is frequently supported by a default hex viewer and an optional 
disassembly view. This should improve over time.

## Apple Archive Format

* All file types are text.

## Binary II, BinSCII, ShrinkIt, ProDOS

* Note that, until ProDOS is migrated, the supported types with resource forks will fail.
* These tables are initially generated with the [generate-filetypes.sh](scripts/generate-filetypes.sh) Bash script.
* The output is generated from the [file-type-magic.json](lib/ac-api/src/main/resources/file-type-magic.json) file.
* The sources are from a combination of sources, see [this ticket](https://github.com/a2infinitum/apple2-filetypes/issues/8).

### Supported

| Code | Abbr. | Aux. Type | Description |
| :---: | :---:  | :---: | :--- |
| $02 | PCD | --- | Pascal code |
| $03 | PTX | --- | Pascal text |
| $04 | TXT | --- | ASCII text [Random-access record-length] |
| $04 | TXT | $1080 | GSummer MD5 |
| $06 | BIN | --- | Binary [Load address in bank 0] |
| $09 | BA3 | --- | Apple /// BASIC program |
| $0C | SOS | --- | Apple /// SOS System |
| $1A | AWP | --- | AppleWorks Word Processor [Upper-/lowercase in name] |
| $21 | IPS | --- | Instant Pascal source |
| $42 | FTD | --- | File Type Descriptors [Search order] |
| $50 | GWP | $5445 | Teach document [Application Specific] |
| $50 | GWP | $8010 | AppleWorks GS Word processor [Application Specific] |
| $6F | HDV | --- | PC Transporter volume |
| $A0 | WP | --- | WordPerfect document [WordPerfect] |
| $B0 | SRC | --- | Apple IIgs source code [APW Language type] |
| $B0 | SRC | $0001 | APW Text file |
| $B0 | SRC | $0003 | APW 65816 Assembly source code |
| $B0 | SRC | $0005 | ORCA/Pascal source code |
| $B0 | SRC | $0006 | APW command file |
| $B0 | SRC | $0008 | ORCA/C source code |
| $B0 | SRC | $0009 | APW Linker command file |
| $B0 | SRC | $000A | APW C source code |
| $B0 | SRC | $000C | ORCA/Desktop command file |
| $B0 | SRC | $0015 | APW Rez source file |
| $B0 | SRC | $0017 | Installer script [Application-Specific] |
| $B0 | SRC | $001E | TML Pascal source code |
| $B0 | SRC | $0116 | ORCA/Disassembler script [Application Specific] |
| $B0 | SRC | $0503 | SDE Assembler source code [Application Specific] |
| $B0 | SRC | $0506 | SDE command script [Application Specific] |
| $B0 | SRC | $0601 | Nifty List data [Application-Specific] |
| $B0 | SRC | $0719 | PostScript file [Application-Specific] |
| $E0 | LBR | $0005 | DiskCopy disk image [Application-Specific] |
| $E0 | LBR | $0100 | Apple 5.25 disk image |
| $E0 | LBR | $0101 | Profile 5MB disk image |
| $E0 | LBR | $0102 | Profile 10MB disk image |
| $E0 | LBR | $0103 | Apple 3.5 disk image |
| $E0 | LBR | $0114 | Floppy disk image |
| $E0 | LBR | $0120 | DiskCopy 6 disk image |
| $E0 | 2MG | $0130 | Universal Disk Image file |
| $E0 | LBR | $8000 | Binary II File [Application Specific] |
| $E0 | SHK | $8002 | ShrinkIt (NuFX) document [Application Specific] |
| $FC | BAS | --- | AppleSoft BASIC program |
| $FD | VAR | --- | AppleSoft BASIC variables |
| $FF | SYS | --- | ProDOS 8 application |

### To Be Considered

| Code | Abbr. | Aux. Type | Description |
| :---: | :---:  | :---: | :--- |
| $00 | NON | --- | Unknown |
| $05 | PDA | --- | Pascal data |
| $07 | FNT | --- | Apple /// Font |
| $08 | FOT | --- | Apple II or /// Graphics |
| $08 | FOT | $4000 | Packed Hi-Res Image [Image Format] |
| $08 | FOT | $4001 | Packed Double Hi-Res Image [Image Format] |
| $08 | FOT | $8001 | Printographer Packed HGR file [Image Format] |
| $08 | FOT | $8002 | Printographer Packed DHGR file [Image Format] |
| $08 | FOT | $8003 | Softdisk Hi-Res image [Application-Specific] |
| $08 | FOT | $8004 | Softdisk Double Hi-Res [Application-Specific] |
| $08 | FOT | $8066 | CiderPress LZ4FH 'Fadden Hires' Image |
| $0A | DA3 | --- | Apple /// BASIC data |
| $0B | WPF | --- | Apple II or /// Word Processor |
| $0B | WPF | $8001 | Write This Way document [Application Specific] |
| $0B | WPF | $8002 | Writing & Publishing document [Application Specific] |
| $0F | DIR | --- | Folder |
| $10 | RPD | --- | Apple /// RPS data |
| $11 | RPI | --- | Apple /// RPS index |
| $12 | AFD | --- | Apple /// AppleFile discard |
| $13 | AFM | --- | Apple /// AppleFile model |
| $14 | AFR | --- | Apple /// AppleFile report format |
| $15 | SCL | --- | Apple /// screen library |
| $16 | PFS | --- | PFS document |
| $16 | PFS | $0001 | PFS:File document [Program Specific] |
| $16 | PFS | $0002 | PFS:Write document [Program Specific] |
| $16 | PFS | $0003 | PFS:Graph document [Program Specific] |
| $16 | PFS | $0004 | PFS:Plan document [Program Specific] |
| $16 | PFS | $0016 | PFS internal data [Program Specific] |
| $19 | ADB | --- | AppleWorks Data Base [Upper-/lowercase in name] |
| $1B | ASP | --- | AppleWorks Spreadsheet [Upper-/lowercase in name] |
| $20 | TDM | --- | Desktop Manager document |
| $22 | UPV | --- | UCSD Pascal Volume |
| $29 | $29 | --- | Apple /// SOS Dictionary |
| $2A | 8SC | --- | Apple II Source Code [Application Specific] |
| $2A | 8SC | $8001 | EBBS command script |
| $2B | 8OB | --- | Apple II Object Code [Application Specific] |
| $2B | 8OB | $8001 | GBBS Pro object Code [Application Specific] |
| $2C | 8IC | --- | Apple II Interpreted Code [Application Specific] |
| $2C | 8IC | $8003 | APEX Program File [Application Specific] |
| $2C | 8IC | $8005 | EBBS tokenized command script |
| $2D | 8LD | --- | Apple II Language Data [Application Specific] |
| $2D | 8LD | $8006 | EBBS message bundle |
| $2D | 8LD | $8007 | EBBS compressed message bundle |
| $2E | P8C | --- | ProDOS 8 code module [Application Specific] |
| $2E | P8C | $8001 | Davex 8 Command [Application Specific] |
| $2E | PTP | $8002 | Point-to-Point drivers [Application Specific] |
| $2E | PTP | $8003 | Point-to-Point code [Application Specific] |
| $2E | P8C | $8004 | Softdisk printer driver |
| $40 | DIC | --- | Dictionary file [Application Specific] |
| $41 | $41 | --- | OCR data [Application Specific] |
| $41 | $41 | $8001 | InWords OCR font table [Application Specific] |
| $43 | $43 | --- | Peripheral data [Application-Specific] |
| $43 | $43 | $8001 | Express document |
| $44 | $44 | --- | Personal information |
| $44 | $44 | $8001 | ResuMaker personal information |
| $44 | $44 | $8002 | ResuMaker resume |
| $44 | $44 | $8003 | II Notes document |
| $44 | $44 | $8004 | Softdisk scrapbook document |
| $44 | $44 | $8005 | Don't Forget document |
| $44 | $44 | $80FF | What To Do data |
| $44 | $44 | $BEEF | Table Scraps scrapbook |
| $45 | $45 | --- | Mathematical document |
| $45 | $45 | $8001 | GSymbolix 3D graph document |
| $45 | $45 | $8002 | GSymbolix formula document |
| $45 | $45 | $8001 | AutoSave profiles |
| $50 | GWP | --- | Apple IIgs Word Processor |
| $50 | GWP | $8001 | DeluxeWrite document [Application Specific] |
| $50 | GWP | $8003 | Personal Journal document [Application-Specific] |
| $50 | GWP | $8011 | Softdisk issue text [Application-Specific] |
| $51 | GSS | --- | Apple IIgs Spreadsheet |
| $51 | GSS | $2358 | QC Calc spreadsheet |
| $51 | GSS | $8010 | AppleWorks GS Spreadsheet [Application Specific] |
| $52 | GDB | --- | Apple IIgs Data Base |
| $52 | GDB | $8001 | GTv database [Application Specific] |
| $52 | GDB | $8010 | AppleWorks GS Data Base [Application Specific] |
| $52 | GDB | $8011 | AppleWorks GS DB Template [Application Specific] |
| $52 | GDB | $8013 | GSAS database [Application Specific] |
| $52 | GDB | $8014 | GSAS accounting journals [Application Specific] |
| $52 | GDB | $8015 | Address Manager document [Application Specific] |
| $52 | GDB | $8016 | Address Manager defaults [Application-Specific] |
| $52 | GDB | $8017 | Address Manager index [Application-Specific] |
| $53 | DRW | --- | Drawing |
| $53 | DRW | $8002 | Graphic Disk Labeler document [Application Specific] |
| $53 | DRW | $8010 | AppleWorks GS Graphics [Application Specific] |
| $54 | GDP | --- | Desktop Publishing |
| $54 | GDP | $8002 | GraphicWriter document [Application Specific] |
| $54 | GDP | $8003 | Label It document [Application-Specific] |
| $54 | GDP | $8010 | AppleWorks GS Page Layout [Application Specific] |
| $54 | GDP | $DD3E | Medley document [Application Specific] |
| $55 | HMD | --- | Hypermedia [Application Specific] |
| $55 | HMD | $0001 | HyperCard IIgs stack [Application Specific] |
| $55 | HMD | $8001 | Tutor-Tech document [Application Specific] |
| $55 | HMD | $8002 | HyperStudio document [Application Specific] |
| $55 | HMD | $8003 | Nexus document [Application Specific] |
| $55 | HMD | $8004 | HyperSoft stack [Application-Specific] |
| $55 | HMD | $8005 | HyperSoft card [Application-Specific] |
| $55 | HMD | $8006 | HyperSoft external command [Application-Specific] |
| $56 | EDU | --- | Educational Data [Application Specific] |
| $56 | EDU | $8001 | Tutor-Tech Scores [Application Specific] |
| $56 | EDU | $8007 | GradeBook Data [Application-specific] |
| $57 | STN | --- | Stationery |
| $57 | STN | $8003 | Music Writer format [Application Specific] |
| $58 | HLP | --- | Help File |
| $58 | HLP | $8002 | Davex 8 Help File [Application Specific] |
| $58 | HLP | $8005 | MICOL Advanced BASIC help file [Application Specific] |
| $58 | HLP | $8006 | Locator help document [Application-Specific] |
| $58 | HLP | $8007 | Personal Journal help [Application-Specific] |
| $58 | HLP | $8008 | Home Refinancer help [Application-Specific] |
| $58 | HLP | $8009 | The Optimizer help [Application Specific] |
| $58 | HLP | $800A | Text Wizard help |
| $58 | HLP | $800B | WordWorks Pro help system |
| $58 | HLP | $800C | Sound Wizard help |
| $58 | HLP | $800D | SeeHear help system |
| $58 | HLP | $800E | QuickForms help system |
| $58 | HLP | $800F | Don't Forget help system |
| $59 | COM | --- | Communications File [Application Specific] |
| $59 | COM | $8010 | AppleWorks GS Communications [Application Specific] |
| $5A | CFG | --- | Configuration file [Application Specific] |
| $5A | CFG | $0000 | Sound settings files [Identified by name] |
| $5A | CFG | $0002 | Battery RAM configuration |
| $5A | CFG | $0003 | AutoLaunch preferences [Application Specific] |
| $5A | CFG | $0004 | SetStart preferences |
| $5A | CFG | $0005 | GSBug configuration [Application Specific] |
| $5A | CFG | $0006 | Archiver preferences |
| $5A | CFG | $0007 | Archiver Table of Contents |
| $5A | CFG | $0008 | Font Manager data |
| $5A | CFG | $0009 | Print Manager data |
| $5A | CFG | $000A | IR preferences |
| $5A | CFG | $8001 | Master Tracks Jr. preferences |
| $5A | CFG | $8002 | GraphicWriter preferences [Application Specific] |
| $5A | CFG | $8003 | Z-Link configuration [Application Specific] |
| $5A | CFG | $8004 | JumpStart configuration [Application Specific] |
| $5A | CFG | $8005 | Davex 8 configuration [Application Specific] |
| $5A | CFG | $8006 | Nifty List configuration [Application Specific] |
| $5A | CFG | $8007 | GTv videodisc configuration [Application Specific] |
| $5A | CFG | $8008 | GTv Workshop configuration [Application Specific] |
| $5A | PTP | $8009 | Point-to-Point preferences [Application Specific] |
| $5A | CFG | $800A | ORCA/Disassembler preferences [Application Specific] |
| $5A | CFG | $800B | SnowTerm preferences [Application Specific] |
| $5A | CFG | $800C | My Word! preferences [Application Specific] |
| $5A | CFG | $800D | Chipmunk configuration [Application Specific] |
| $5A | CFG | $8010 | AppleWorks GS configuration [Application Specific] |
| $5A | CFG | $8011 | SDE Shell preferences [Application Specific] |
| $5A | CFG | $8012 | SDE Editor preferences [Application Specific] |
| $5A | CFG | $8013 | SDE system tab ruler [Application Specific] |
| $5A | CFG | $8014 | Nexus configuration [Application Specific] |
| $5A | CFG | $8015 | DesignMaster preferences [Application Specific] |
| $5A | CFG | $801A | MAX/Edit keyboard template [Application-Specific] |
| $5A | CFG | $801B | MAX/Edit tab ruler set [Application-Specific] |
| $5A | CFG | $801C | Platinum Paint preferences [Application Specific] |
| $5A | CFG | $801D | Sea Scan 1000 preferences [Application-Specific] |
| $5A | CFG | $801E | Allison preferences [Application Specific] |
| $5A | CFG | $801F | Gold of the Americas options [Application-Specific] |
| $5A | CFG | $8021 | GSAS accounting setup [Application Specific] |
| $5A | CFG | $8022 | GSAS accounting document [Application Specific] |
| $5A | CFG | $8023 | UtilityLaunch preferences [Application-Specific] |
| $5A | CFG | $8024 | Softdisk configuration [Application Specific] |
| $5A | CFG | $8025 | Quit-To configuration [Application Specific] |
| $5A | CFG | $8026 | Big Edit Thing preferences [Application-Specific] |
| $5A | CFG | $8027 | ZMaker preferences [Application-Specific] |
| $5A | CFG | $8028 | Minstrel configuration [Application-Specific] |
| $5A | CFG | $8029 | WordWorks Pro preferences [Application-Specific] |
| $5A | CFG | $802B | Pointless preferences [Application-Specific] |
| $5A | CFG | $802E | Label It configuration [Application-Specific] |
| $5A | CFG | $802F | Cool Cursor document [Application-Specific] |
| $5A | CFG | $8030 | Locator preferences [Application-Specific] |
| $5A | CFG | $8031 | Replicator preferences [Application-Specific] |
| $5A | CFG | $8033 | Kangaroo configuration |
| $5A | CFG | $8034 | Kangaroo data |
| $5A | CFG | $8035 | Home Refinancer preferences [Application-Specific] |
| $5A | CFG | $8035 | Home Refinancer preferences |
| $5A | CFG | $8036 | Easy Eyes settings |
| $5A | CFG | $8037 | The Optimizer settings |
| $5A | CFG | $8038 | Text Wizard settings |
| $5A | CFG | $803B | Disk Access II preferences |
| $5A | CFG | $803D | Quick DA configuration |
| $5A | CFG | $803E | Crazy 8s preferences |
| $5A | CFG | $803F | Sound Wizard settings |
| $5A | CFG | $8041 | Quick Window configuration |
| $5A | CFG | $8044 | Universe Master disk map |
| $5A | CFG | $8046 | Autopilot configuration |
| $5A | CFG | $8047 | EGOed preferences |
| $5A | CFG | $8049 | Quick DA preferences |
| $5A | CFG | $804B | HardPressed volume preferences |
| $5A | CFG | $804C | HardPressed global preferences |
| $5A | CFG | $804D | HardPressed profile |
| $5A | CFG | $8050 | Don't Forget settings |
| $5A | CFG | $8052 | ProBOOT preferences |
| $5A | CFG | $8054 | Battery Brain preferences |
| $5A | CFG | $8055 | Rainbow configuration |
| $5A | CFG | $8061 | TypeSet preferences |
| $5A | CFG | $8063 | Cool Cursor preferences |
| $5A | CFG | $8069 | Spectrum preferences |
| $5A | CFG | $806E | Balloon preferences |
| $5A | CFG | $80FE | Special Edition configuration |
| $5A | CFG | $80FF | Sun Dial preferences |
| $5B | ANM | --- | Animation file [Application Specific] |
| $5B | ANM | $8001 | Cartooners movie [Application Specific] |
| $5B | ANM | $8002 | Cartooners actors [Application Specific] |
| $5B | ANM | $8005 | Arcade King Super document [Application Specific] |
| $5B | ANM | $8006 | Arcade King DHRG document [Application Specific] |
| $5B | ANM | $8007 | DreamVision movie [Application Specific] |
| $5C | MUM | --- | Multimedia document [Application Specific] |
| $5C | MUM | $8001 | GTv multimedia playlist [Application Specific] |
| $5D | ENT | --- | Game/Entertainment document [Application Specific] |
| $5D | ENT | $8001 | Solitaire Royale document [Application Specific] |
| $5D | ENT | $8002 | BattleFront scenario |
| $5D | ENT | $8003 | BattleFront saved game |
| $5D | ENT | $8004 | Gold of the Americas game [Application-Specific] |
| $5D | ENT | $8006 | Blackjack Tutor document [Application Specific] |
| $5D | ENT | $8008 | Canasta document |
| $5D | ENT | $800B | Word Search document |
| $5D | ENT | $800C | Tarot deal |
| $5D | ENT | $800D | Tarot tournament |
| $5D | ENT | $800E | Full Metal Planet game |
| $5D | ENT | $800F | Full Metal Planet player |
| $5D | ENT | $8010 | Quizzical high scores [Application-Specific] |
| $5D | ENT | $8011 | Meltdown high scores [Application-Specific] |
| $5D | ENT | $8012 | BlockWords high scores [Application-Specific] |
| $5D | ENT | $8013 | Lift-A-Gon scores |
| $5D | ENT | $8014 | Softdisk Adventure |
| $5D | ENT | $8015 | Blankety Blank document |
| $5D | ENT | $8016 | Son of Star Axe champion |
| $5D | ENT | $8017 | Digit Fidget high scores |
| $5D | ENT | $8018 | Eddie map |
| $5D | ENT | $8019 | Eddie tile set |
| $5D | ENT | $801A | Les Passagers du Vent party file |
| $5D | ENT | $801B | Bill Palmer party file |
| $5D | ENT | $801C | Brutal Deluxe game party file |
| $5D | ENT | $801D | L'Egérie party file |
| $5D | ENT | $801E | Canal Meurtre party file |
| $5D | ENT | $801F | Tout a disparu party file |
| $5D | ENT | $8020 | Le retour du Dr Genius |
| $5D | ENT | $8021 | La Belle Zohra |
| $5D | ENT | $8022 | reserved |
| $5D | ENT | $8023 | Time Pilot |
| $5D | ENT | $8024 | reserved |
| $5D | ENT | $8025 | Kontrabant 2 |
| $5D | ENT | $8026 | Kontrabant 1 |
| $5D | ENT | $8027 | Le mystère de Kikekankoi |
| $5D | ENT | $8028 | Boulder Dash |
| $5D | ENT | $8029 | L'Affaire Santa Fe |
| $5D | ENT | $802A | reserved |
| $5D | ENT | $802B | Athanor |
| $5D | ENT | $802C | reserved |
| $5D | ENT | $802D | reserved |
| $5D | ENT | $8122 | Wolfenstein 3D scenario |
| $5D | ENT | $8123 | Wolfenstein 3D saved game |
| $5E | DVU | --- | Development utility document [Application Specific] |
| $5E | DVU | $0001 | Resource file |
| $5E | DVU | $8001 | ORCA/Disassembler template [Application Specific] |
| $5E | DVU | $8003 | DesignMaster document [Application Specific] |
| $5E | DVU | $8008 | ORCA/C symbol file |
| $5F | FIN | --- | Financial document [Application Specific] |
| $5F | FIN | $8001 | Your Money Matters document [Application Specific] |
| $5F | FIN | $8002 | Home Refinancer document [Application Specific] |
| $6B | BIO | --- | PC Transporter BIOS |
| $6D | TDR | --- | PC Transporter driver |
| $6E | PRE | --- | PC Transporter pre-boot |
| $AB | GSB | --- | Apple IIgs BASIC program |
| $AC | TDF | --- | Apple IIgs BASIC TDF |
| $AD | BDF | --- | Apple IIgs BASIC data |
| $AF | $AF | --- | Apple IIgs interpreted code |
| $B1 | OBJ | --- | Apple IIgs object code |
| $B2 | LIB | --- | Apple IIgs Library file |
| $B3 | S16 | --- | GS/OS application |
| $B4 | RTL | --- | GS/OS Run-Time Library |
| $B5 | EXE | --- | GS/OS Shell application |
| $B6 | PIF | --- | Permanent initialization file [Not loaded if bit 15 set] |
| $B7 | TIF | --- | Temporary initialization file [Not loaded if bit 15 set] |
| $B8 | NDA | --- | New desk accessory [Not loaded if bit 15 set] |
| $B9 | CDA | --- | Classic desk accessory [Not loaded if bit 15 set] |
| $BA | TOL | --- | Tool |
| $BB | DVR | --- | Apple IIgs Device Driver file [Not loaded if bit 15 set] |
| $BB | DVR | $0070 | GNO/ME terminal device driver |
| $BB | DVR | $7E02 | Spectrum drivers (Application specific) |
| $BB | DVR | $7E02 | Spectrum serial port or HTML Engine |
| $BB | DVR | $7F01 | GTv videodisc serial driver [Application Specific] |
| $BB | DVR | $7F02 | GTv videodisc game port driver [Application Specific] |
| $BC | LDF | --- | Load file (generic) |
| $BC | LDF | $4001 | Nifty List Module [Application Specific] |
| $BC | LDF | $4002 | Super Info module [Application Specific] |
| $BC | LDF | $4004 | Twilight document [Application Specific] |
| $BC | LDF | $4006 | Foundation resource editor |
| $BC | LDF | $4007 | HyperStudio New Button Action [Application-Specific] |
| $BC | LDF | $4008 | HyperStudio Screen Transition [Application-Specific] |
| $BC | LDF | $4009 | DreamGrafix module [Application Specific] |
| $BC | LDF | $400A | HyperStudio Extra utility [Application-Specific] |
| $BC | LDF | $400F | HardPressed compression module |
| $BC | LDF | $4010 | Graphic Exchange translator |
| $BC | LDF | $4011 | Desktop Enhancer blanker |
| $BC | LDF | $4015 | Spectrum plugin Display [Application specific] |
| $BC | LDF | $4080 | Spectrum XCMD [Appliction specific] |
| $BC | LDF | $4083 | Marineti link layer module |
| $BD | FST | --- | GS/OS File System Translator [Not loaded if bit 15 set] |
| $BE | $BE | --- | Translator |
| $BF | DOC | --- | GS/OS document |
| $C0 | PNT | --- | Packed Super Hi-Res picture [Application Specific] |
| $C0 | PNT | $0000 | Paintworks Packed picture [Application Specific] |
| $C0 | PNT | $0001 | Packed Super Hi-Res Image [Application Specific] |
| $C0 | PNT | $0002 | Apple Preferred Format picture [Application Specific] |
| $C0 | PNT | $0003 | Packed QuickDraw II PICT file [Application Specific] |
| $C0 | PNT | $0080 | TIFF document |
| $C0 | PNT | $0081 | JFIF (JPEG) document |
| $C0 | PNT | $8001 | GTv background image [Application Specific] |
| $C0 | PNT | $8005 | DreamGrafix document [Application Specific] |
| $C0 | PNT | $8006 | GIF document [Application-Specific] |
| $C0 | LZ4 | $BDBD | LZ4 document [Application-Specific] |
| $C1 | PIC | --- | Super Hi-Res picture [Application Specific] |
| $C1 | PIC | $0000 | Super Hi-Res Screen image [Application Specific] |
| $C1 | PIC | $0001 | QuickDraw PICT file [Application Specific] |
| $C1 | PIC | $0002 | Super Hi-Res 3200 color screen image |
| $C1 | PIC | $8001 | Allison raw image doc. [Application Specific] |
| $C1 | PIC | $8002 | ThunderScan image doc. [Application Specific] |
| $C1 | PIC | $8003 | DreamGrafix document [Application-Specific] |
| $C2 | ANI | --- | Paintworks animation |
| $C2 | GSLA | $8005 | Paintworks animation |
| $C3 | PAL | --- | Paintworks palette |
| $C5 | OOG | --- | Object-oriented graphics [Application Specific] |
| $C5 | OOG | $8000 | Draw Plus document [Application Specific] |
| $C5 | OOG | $C000 | DYOH: Architecture doc. [Application Specific] |
| $C5 | OOG | $C001 | DYOH predrawn objects [Application Specific] |
| $C5 | OOG | $C002 | DYOH custom objects [Application Specific] |
| $C5 | OOG | $C003 | DYOH clipboard [Application Specific] |
| $C5 | OOG | $C004 | [Application Specific] |
| $C5 | OOG | $C005 | [Application Specific] |
| $C5 | OOG | $C006 | DYOH: Landscape Document [Application Specific] |
| $C5 | OOG | $C007 | PyWare Document [Application-Specific] |
| $C6 | SCR | --- | Script [Application Specific] |
| $C6 | SCR | $8001 | Davex 8 script |
| $C6 | SCR | $8002 | Universe Master backup script |
| $C6 | SCR | $8003 | Universe Master Chain script |
| $C7 | CDV | --- | Control Panel document [Not loaded if bit 15 set] |
| $C8 | FON | --- | Font |
| $C8 | FON | $0000 | Font (Standard Apple IIgs QuickDraw II Font) [Reserved] |
| $C8 | FON | $0001 | TrueType font resource |
| $C8 | FON | $0008 | Postscript font resource |
| $C8 | FON | $0081 | TrueType font file |
| $C8 | FON | $0088 | Postscript font file |
| $C9 | FND | --- | Finder data |
| $CA | ICN | --- | Icons |
| $D5 | MUS | --- | Music sequence [Application Specific] |
| $D5 | MUS | $0000 | Music Construction Set song [Application Specific] |
| $D5 | MUS | $0001 | MIDI Synth sequence |
| $D5 | MUS | $0007 | SoundSmith document [Application Specific] |
| $D5 | NTP | $0008 | NinjaTrackerPlus sequence [Application Specific] |
| $D5 | MUS | $8002 | Diversi-Tune sequence [Application Specific] |
| $D5 | MUS | $8003 | Master Tracks Jr. sequence [Application Specific] |
| $D5 | MUS | $8004 | Music Writer sequence |
| $D5 | MUS | $8005 | Arcade King Super music [Application Specific] |
| $D5 | MUS | $8006 | Music Composer file |
| $D5 | MUS | $D0E7 | Electric Duet [Application Specific] |
| $D6 | INS | --- | Instrument [Application Specific] |
| $D6 | INS | $0000 | Music Construction Set instrument |
| $D6 | INS | $0001 | MIDI Synth instrument |
| $D6 | INS | $8002 | Diversi-Tune instrument [Application Specific] |
| $D7 | MID | --- | MIDI data |
| $D7 | MID | $0000 | MIDI standard data [Application Specific] |
| $D7 | MID | $0080 | MIDI System Exclusive data |
| $D7 | MID | $8001 | MasterTracks Pro Sysex file |
| $D8 | SND | --- | Sampled sound [Application Specific] |
| $D8 | SND | $0000 | Audio IFF document [Application Specific] |
| $D8 | SND | $0001 | AIFF-C document [Application Specific] |
| $D8 | SND | $0002 | ASIF instrument [Application Specific] |
| $D8 | SND | $0003 | Sound resource file [Application-Specific] |
| $D8 | SND | $0004 | MIDI Synth wave data |
| $D8 | SND | $0005 | Compact-Disc Digital Audio Track |
| $D8 | SND | $0006 | Compact-Disc Digital Data Track |
| $D8 | SND | $8001 | HyperStudio sound [Application Specific] |
| $D8 | SND | $8002 | Arcade King Super sound [Application Specific] |
| $D8 | SND | $8003 | SoundOff! sound bank [Application-Specific] |
| $D9 | TTS | --- | Text-To-Speech (via S.A.M.) |
| $D9 | TTS | $0001 | Text-To-Speech (via S.A.M.) |
| $DB | DBM | --- | DB Master document [Application Specific] |
| $DB | DBM | $0001 | DB Master document [Application Specific] |
| $E0 | LBR | --- | Archival library [Application Specific] |
| $E0 | LBR | $0000 | ALU library [Carolina System Software] |
| $E0 | LBR | $0001 | AppleSingle File [Application Specific] |
| $E0 | LBR | $0002 | AppleDouble Header File [Application Specific] |
| $E0 | LBR | $0003 | AppleDouble Data File [Application Specific] |
| $E0 | LBR | $0004 | Archiver archive |
| $E0 | LBR | $0104 | SCSI device image |
| $E0 | LBR | $0105 | SCSI hard disk image |
| $E0 | LBR | $0106 | SCSI tape image |
| $E0 | LBR | $0107 | SCSI CD-ROM image |
| $E0 | LBR | $010E | RAM disk image |
| $E0 | LBR | $010F | ROM disk image |
| $E0 | LBR | $0110 | File server image |
| $E0 | LBR | $0113 | Hard disk image |
| $E0 | LBR | $0115 | Tape image |
| $E0 | LBR | $011E | AppleTalk file server image |
| $E0 | LBR | $8001 | AppleLink ACU document [Application Specific] |
| $E0 | LBR | $8003 | 360 MS archive file |
| $E0 | LBR | $8004 | Davex archived volume [Application Specific] |
| $E0 | LBR | $8006 | EZ Backup Saveset doc. [Application Specific] |
| $E0 | LBR | $8007 | ELS DOS 3.3 volume [Application Specific] |
| $E0 | LBR | $8009 | UtilityWorks document [Application-Specific] |
| $E0 | LBR | $800A | Replicator document [Application-Specific] |
| $E0 | LBR | $800B | AutoArk compressed document |
| $E0 | LBR | $800C | Bill Tudor's SixPack Encrypt/Decrypt [Application-Specific] |
| $E0 | LBR | $800D | HardPressed compressed file (data fork compressed) |
| $E0 | LBR | $800E | HardPressed compressed file (rsrc fork compressed) |
| $E0 | LBR | $800F | HardPressed compressed file (both forks compressed) |
| $E0 | LBR | $8010 | LHA archive |
| $E1 | ATK | --- | AppleTalk data |
| $E1 | ATK | $0001 | AppleTalk data |
| $E2 | ATK | --- | AppleTalk data |
| $E2 | ATK | $FFFF | EasyMount document |
| $EE | R16 | --- | EDASM 816 relocatable file |
| $EF | PAS | --- | Pascal area |
| $F0 | CMD | --- | BASIC command |
| $F1 | $F1 | --- | User #1 |
| $F2 | $F2 | --- | User #2 |
| $F3 | $F3 | --- | User #3 |
| $F4 | $F4 | --- | User #4 |
| $F5 | $F5 | --- | User #5 |
| $F6 | $F6 | --- | User #6 |
| $F7 | $F7 | --- | User #7 |
| $F8 | $F8 | --- | User #8 |
| $F9 | OS | --- | GS/OS System file |
| $FA | INT | --- | Integer BASIC program |
| $FB | IVR | --- | Integer BASIC variables |
| $FE | REL | --- | Relocatable code |

### To Be Ignored

| Code | Abbr. | Aux. Type | Description |
| :---: | :---:  | :---: | :--- |
| $01 | BAD | --- | Bad blocks |
| $38 | $38 | --- | Reserved |
| $39 | $39 | --- | Reserved |
| $3A | $3A | --- | Reserved |
| $3B | $3B | --- | Reserved |
| $3C | $3C | --- | Reserved |
| $3D | $3D | --- | Reserved |
| $3E | $3E | --- | Reserved |
| $3F | $3F | --- | Reserved |

## GameDOS

| Type | Description |
| :---: | :--- |
| `A` | Applesoft |
| `B` | Binary |
| `T` | Text* |

* Text is somewhat made-up. It was part of future plans.

## Gutenberg

| Type | Description |
| :---: | :--- |
| `P` | Program file |
| `L`, ` ` | Word processing document |

## Pascal

| Type | Description |
| :---: | :--- |
| `CODE` | Program (not supported yet) |
| `TEXT` | Text File |
| `DATA` | Data |

## RDOS

| Type | Description |
| :---: | :--- |
| `A` | AppleSoft |
| `B` | Binary |
| `T` | Text |

## US-DOS

| Extension | Type | Description |
| :--- | :--- | :--- |
| `BAS` | BASIC | Applesoft |
| `BAT` | Text | Batch file |
| `BIN` | Binary | Generic binary file |
| `COM` | Program | Program file |
| `HLP` | Text | Help file |
| `TXT` | Text | Text file |

## Zip Archive

| Extension | Type | Description |
| :--- | :---: | :--- |
| `*.txt` | Text | Text file |
| `*.c`, `*.h` | Text | C source code |
| `*.cc` | Text | C++ source code |
| `*.pas` | Text | Pascal source code |
| `*.src` | Text | Source code |
| `*.do`, `*.do.gz` | Image | 16-sector DOS ordered disk image |
| `*.d16`, `*.d16.gz` | Image | 16-sector DOS ordered disk image |
| `*.dsk`, `*.dsk.gz` | Image | 16-sector disk image |
| `*.d13`, `*.d13.gz` | Image | 16-sector DOS ordered disk image |
| `*.nib`, `*.nib.gz` | Image | Nibble ordered disk image |
| `*.po`, `*.po.gz` | Image | 16-sector ProDOS ordered disk image |
| `*.2mg`, `*.2img` | Image | Universal disk image |
| `*.woz` | Image | WOZ disk image |
| `*.dc` | Image | Disk copy image |
| `*.hdv` | Image | ApplePC hard disk image |
| `*.bnx`, `*.bny`, `*.bqy`,<br/>`*.bse`, `*.bxy` | Image | Binary II archive | 
| `*.bsc`, `*.bsq` | Image | BinSCII archive |
| `*.shk`, `*.sdk` | Image | ShkinkIt archive |
| `*.zip` | Image | Zip archive |
