# `ac`, extended

This is a revamp of the venerable `ac` command-line utility with a more modern command-line interface.

# Sample Run

All of the commands use `-d` to designate the disk. If there are many commands, setting the environment variable `ACX_DISK_NAME` can be used to simplify commands. 

For example, this sequence:
1. Creates a ProDOS disk image (pulling ProDOS from the 2.4.2 system master).
2. Imports and tokenizes the sample `startup.bas` program and places it on the disk as `STARTUP`.
3. Lists the resulting disk.

```
$ cat > startup.bas
10 TEXT:HOME:GR
20 FOR Y=0 TO 3
30 FOR X=0 TO 3
40 COLOR=Y*4+X
50 FOR A=0 TO 9  
60 HLIN X*10,X*10+9 AT Y*10+A
70 NEXT A,X,Y
80 END
<ctrl+D>

$ export ACX_DISK_NAME=sample.po
$ acx create --format=ProDOS_2_4_2.dsk --name=SAMPLES --size=140k --type=prodos
$ acx import --basic startup.bas --name=STARTUP

$ acx list --native
File: sample.po
Name: /SAMPLES/
* PRODOS          SYS      035 01/02/2022 01/13/2018     17,128          
* BASIC.SYSTEM    SYS      021 01/02/2022 01/13/2018     10,240 A=$2000  
  STARTUP         BAS      001 01/02/2022 01/02/2022         97 A=$0801  
ProDOS format; 110592 bytes free; 32768 bytes used.
```


# Usage

```
$ acx --help                                                                    
Usage: acx [-hVv] [--debug] [--quiet] [COMMAND]

'acx' experimental utility

Options:
      --debug     Show detailed stack traces.
  -h, --help      Show this help message and exit.
      --quiet     Turn off all logging.
  -v, --verbose   Be verbose. Multiple occurrences increase logging.
  -V, --version   Print version information and exit.

Commands:
  compare          Compare two disk images.
  convert          Uncompress a ShrinkIt or Binary II file; or convert a
                     DiskCopy 4.2 image into a ProDOS disk image.
  copy, cp         Copy files between disks.
  create, mkdisk   Create a disk image.
  delete, del, rm  Delete file(s) from a disk image.
  diskmap, map     Show disk usage map.
  dump             Dump a block or sector.
  export, x, get   Export file(s) from a disk image.
  dups             Find duplicate files.
  help             Displays help information about the specified command
  import, put      Import file onto disk.
  info, i          Show information on a disk image(s).
  list, ls         List directory of disk image(s).
  lock             Lock file(s) on a disk image.
  mkdir, md        Create a directory on disk.
  read             Read a block or sector.
  rename, ren      Rename file on a disk image.
  rename-disk      Rename volume of a disk image.
  rmdir, rd        Remove a directory on disk.
  unlock           Unlock file(s) on a disk image.
  write            Write a block or sector.
```

## Info

```
$ acx info --help
Usage: acx info [-h] -d=<disk>

Show information on a disk image(s).

Options:
  -d, --disk=<disk>   Image to process [$ACX_DISK_NAME].
  -h, --help          Show help for subcommand.
```

```
$ acx info "Beagle Graphics.dsk" 
File Name: Beagle Graphics.dsk
Disk Name: DISK VOLUME #254
Physical Size (bytes): 143360
Free Space (bytes): 20480
Used Space (bytes): 122880
Physical Size (KB): 140
Free Space (KB): 20
Used Space (KB): 120
Archive Order: DOS
Disk Format: DOS 3.3
Total Sectors: 560
Free Sectors: 80
Used Sectors: 480
Tracks On Disk: 35
Sectors On Disk: 16
```

## List

```
$ acx list --help
Usage: acx list [-hr] [--[no-]column] [--deleted] [--[no-]footer] [--[no-]
                header] -d=<disk> [--globs=<globs>[,<globs>...]]... [-n | -s |
                -l] [--file | --directory] [--text | --json | --csv]

List directory of disk image(s).

Options:
      --[no-]column         Show column headers.
  -d, --disk=<disk>         Image to process [$ACX_DISK_NAME].
      --deleted             Show deleted files.
      --directory           Only include directories.
      --file                Only include files.
      --[no-]footer         Show footer.
      --globs=<globs>[,<globs>...]
                            File glob(s) to match.
  -h, --help                Show help for subcommand.
      --[no-]header         Show header.
  -r, --[no-]recursive      Display directory recursively.

File display formatting:
  -l, --long, --detail      Use long/detailed directory format.
  -n, --native              Use native directory format (default).
  -s, --short, --standard   Use brief directory format.

Output format:
      --csv                 CSV output.
      --json                JSON output.
      --text                Formatted text (default).
```

```
$ acx list --no-recursive DEVCD.HDV 
File: DEVCD.HDV
Name: /DEV.CD/
  TOOLS           DIR      002 06/25/1990 04/13/1989      1,024          
  II.DISK.CENTRAL DIR      001 06/25/1990 04/13/1989        512          
  UTILITIES       DIR      002 06/25/1990 04/13/1989      1,024          
  READ.ME.FIRST   DIR      001 06/25/1990 04/21/1989        512          
  GUIDED.TOURS    DIR      001 06/25/1990 04/13/1989        512          
  FINDER.DATA     FND      001 06/25/1990 10/12/1989        172          
  DEVELOP         DIR      001 07/05/1990 06/25/1990        512          
ProDOS format; 1701376 bytes free; 19270144 bytes used.
```

## Output to a file

`--output <file>`, given before the command name, writes that command's
standard output to the file instead of the console: text as UTF-8 without a
byte order mark, and file bytes (for example `export` to standard output)
unchanged. The file is replaced; add `--append` to add to its end. Error
messages still go to standard error. The file is not created when the command
line itself is wrong.

This is separate from the `-o`/`--output` options of `export`, `read` and
`scan`, which are given after the command name and keep their meaning.

```
$ acx --output listing.json ls -d sample.po --json
$ acx --output report.txt --append info -d sample.po
```

## Batch

`acx batch <manifest>` runs many commands in one process. Each line of the
manifest is one command, written as the words after `acx` (a leading `acx` is
allowed). Words are separated by spaces; `'...'` quotes text exactly, and
inside `"..."` only `\"` and `\` are escapes. A backslash outside quotes is an
ordinary character, so Windows paths need quotes only when they contain
spaces. A word that starts with `#` begins a comment; blank lines are skipped.
Relative paths are relative to the current directory.

```
# build.acx
create -d build/work.po --prodos -n WORK
import -d build/work.po --text-high --name README docs/readme.txt
--output build/listing.json ls -d build/work.po --json
```

```
$ acx batch build.acx
$ acx batch --keep-going --json build.acx > results.json
```

A manifest whose first character is `[` is JSON: an array with one item per
command, each an array of argument strings (or a string read like a line).
Use `-` to read the manifest from standard input.

The batch stops at the first command that fails unless `--keep-going` is
given, then prints one result line per command (`ok`, `failed (<exit code>)`
or `skipped`). `--json` prints the results as one JSON object instead, with
each command's standard output and standard error captured as text. The exit
code is 0 when every command succeeded, 1 when any failed and 2 when the
manifest cannot be read (nothing runs).
