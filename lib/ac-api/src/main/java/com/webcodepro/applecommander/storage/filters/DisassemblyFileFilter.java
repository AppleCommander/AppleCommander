/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2002-2022 by Robert Greene
 * robgreene at users.sourceforge.net
 *
 * This program is free software; you can redistribute it and/or modify it 
 * under the terms of the GNU General Public License as published by the 
 * Free Software Foundation; either version 2 of the License, or (at your 
 * option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but 
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY 
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License 
 * for more details.
 *
 * You should have received a copy of the GNU General Public License along 
 * with this program; if not, write to the Free Software Foundation, Inc., 
 * 59 Temple Place, Suite 330, Boston, MA 02111-1307 USA
 */
package com.webcodepro.applecommander.storage.filters;

import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FileFilter;
import com.webcodepro.applecommander.storage.os.cpm.CpmFileEntry;
import com.webcodepro.applecommander.storage.os.nakedos.NakedosFileEntry;
import com.webcodepro.applecommander.storage.os.pascal.PascalFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import org.applecommander.disassembler.api.Disassembler;
import org.applecommander.disassembler.api.Instruction;
import org.applecommander.disassembler.api.InstructionSet;
import org.applecommander.disassembler.api.mos6502.InstructionSet6502;
import org.applecommander.disassembler.api.z80.InstructionSetZ80;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Disassemble the given set of bytes.
 */
public class DisassemblyFileFilter implements FileFilter {
    private InstructionSet instructionSet;
    private final Map<Integer,String> labels = new HashMap<>();

    private DisassemblyFileFilter() {
    }

    /**
     * A filter for {@link #disassemble(byte[], int)} with the given instruction set. A factory
     * method, not a constructor: the compiler reads every constructor's parameter types when a
     * caller uses any of them, and callers of the public constructor (the SWT filter adapter)
     * have no disassembler classes on their compile path.
     */
    static DisassemblyFileFilter using(InstructionSet instructionSet) {
        DisassemblyFileFilter filter = new DisassemblyFileFilter();
        filter.instructionSet = Objects.requireNonNull(instructionSet);
        return filter;
    }

    public DisassemblyFileFilter(FileEntry fileEntry) {
        // Figure out the likely InstructionSet.
        this.instructionSet = switch (fileEntry) {
            case CpmFileEntry ignored -> InstructionSetZ80.forZ80();
            case NakedosFileEntry ignored -> InstructionSet6502.for65C02();
            case PascalFileEntry ignored -> InstructionSet6502.for6502();
            case ProdosFileEntry ignored -> InstructionSet6502.for65C02();
            default -> InstructionSet6502.for6502();
        };
    }

	public byte[] filter(FileEntry fileEntry) {
        return disassemble(fileEntry.getFileData(), fileEntry.getAddress()).getBytes();
	}

    /**
     * Disassemble {@code data} as loaded at {@code address}, one line per instruction. An
     * instruction cut off by the end of the data is shown as data bytes ({@code .BYTE}), so
     * no byte past the end is shown.
     */
    public String disassemble(byte[] data, int address) {
        labels.clear();
        List<String> libraries = instructionSet.defaults().libraryLabels();
        // TODO once this is rolled into the disassembler API, clean it up
        if (libraries.contains("None")) {
            libraries = Collections.emptyList();
        }
        else if (libraries.contains("All")) {
            libraries = new ArrayList<>(Disassembler.labelGroups());
        }
        List<Instruction> instructions = Disassembler.with(data)
                .startingAddress(address)
                .section(libraries)
                .use(instructionSet)
                .decode(labels);

        int end = address + data.length;
        StringBuilder code = new StringBuilder();
        for (Instruction instruction : instructions) {
            if (instruction.address() >= end) {
                break;
            } else if (instruction.address() + instruction.code().length > end) {
                code.append(emitBytes(instruction.address(),
                        Arrays.copyOf(instruction.code(), end - instruction.address())));
            } else {
                code.append(emitRaw(instruction));
            }
        }
        return code.toString();
	}

    /** A line of data bytes, laid out as {@link #emitRaw} lays out an instruction. */
    private String emitBytes(int address, byte[] bytes) {
        final int bytesPerLine = instructionSet.defaults().bytesPerInstruction();
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.printf("%04X- ", address);
        for (int i = 0; i < bytesPerLine; i++) {
            pw.print(i < bytes.length ? String.format("%02X ", bytes[i]) : "   ");
        }
        pw.printf(" %-10.10s ", labels.getOrDefault(address, ""));
        pw.printf("%-5s ", ".BYTE");
        StringBuilder operands = new StringBuilder();
        for (byte b : bytes) {
            if (!operands.isEmpty()) operands.append(',');
            operands.append(String.format("$%02X", b & 0xff));
        }
        pw.printf("%-30s ", operands);
        pw.println();
        return sw.toString();
    }

	public String getSuggestedFileName(FileEntry fileEntry) {
		String fileName = fileEntry.getFilename().trim();
		if (!fileName.toLowerCase().endsWith(".asm")) {
			fileName = fileName + ".asm";
		}
		return fileName;
	}

    public String emitRaw(Instruction instruction) {
        // TODO once standard formatting is in disassembler API, use that instead
        final int bytesPerLine = instructionSet.defaults().bytesPerInstruction();

        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.printf("%04X- ", instruction.address());

        byte[] code = instruction.code();
        for (int i=0; i<bytesPerLine; i++) {
            if (i >= code.length) {
                pw.print("   ");
            } else {
                pw.printf("%02X ", code[i]);
            }
        }
        pw.printf(" %-10.10s ", labels.getOrDefault(instruction.address(), ""));
        pw.printf("%-5s ", instruction.mnemonic());
        pw.printf("%-30s ", instruction.operands().stream().map(operand -> {
                    if (operand.target().isPresent() && labels.containsKey(operand.target().get().address())) {
                        return operand.format(labels.get(operand.target().get().address()));
                    }
                    else {
                        return operand.format();
                    }
                })
                .collect(Collectors.joining(",")));
        if (instructionSet.defaults().includeDescription()) {
            instruction.description().ifPresent(description -> {
                pw.printf("; %s", description);
            });
        }
        pw.println();

        if (code.length > bytesPerLine) {
            for (int i=bytesPerLine; i<code.length; i++) {
                if (i % bytesPerLine == 0) {
                    if (i > bytesPerLine) pw.println();
                    pw.printf("%04X- ", instruction.address()+i);
                }
                pw.printf("%02X ", code[i]);
            }
            pw.println();
        }
        return sw.toString();
    }
}
