package bfvdesktop2.firmware;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The part of an Intel HEX file that goes on the vario: main flash below the
 * bootloader. Anything else in the file (boot flash, configuration bits, a copy
 * of the bootloader) is left out.
 *
 * The bootloader starts the firmware through a short jump kept just below the
 * bootloader itself. App-only hex files do not have it, so it is added here.
 */
public final class FirmwareImage {

    static final int ROW = 256;
    static final int PAGE = 8 * ROW;
    /** Offset of the bootloader in main flash. Nothing from here on may be written. */
    static final int BOOTLOADER = 0xE800;
    static final int PAGES = BOOTLOADER / PAGE;

    private static final long MAIN_FLASH = 0x1D000000L;
    private static final long MAIN_FLASH_END = 0x1D010000L;
    private static final long BOOT_FLASH = 0x1FC00000L;
    private static final long BOOT_FLASH_END = 0x1FC01800L; // configuration bits included

    /** Jumps to the start of main flash (lui, ori, jr, nop in microMIPS). */
    private static final byte[] START_JUMP = {
            (byte) 0xA2, 0x41, 0x00, (byte) 0xBD, 0x42, 0x50, 0x01, 0x00, (byte) 0x82, 0x45, 0x00, 0x0C};
    private static final int START_JUMP_AT = BOOTLOADER - START_JUMP.length;

    private final byte[] flash = new byte[BOOTLOADER];
    private final boolean[] used = new boolean[PAGES];

    private FirmwareImage() {
        Arrays.fill(flash, (byte) 0xFF);
    }

    public static FirmwareImage read(Path file) throws IOException {
        FirmwareImage image = new FirmwareImage();
        image.parse(Files.readAllLines(file, StandardCharsets.ISO_8859_1));
        image.addStartJump();
        return image;
    }

    /** Save main flash, as read from a vario, as an Intel HEX file that read() accepts. */
    static void save(byte[] flash, Path file) throws IOException {
        StringBuilder hex = new StringBuilder();
        addRecord(hex, 0, 4, new byte[]{(byte) (MAIN_FLASH >> 24), (byte) (MAIN_FLASH >> 16)});
        for (int at = 0; at < flash.length; at += 16) {
            addRecord(hex, at, 0, Arrays.copyOfRange(flash, at, at + 16));
        }
        addRecord(hex, 0, 1, new byte[0]);
        Files.writeString(file, hex, StandardCharsets.ISO_8859_1);
    }

    private static void addRecord(StringBuilder hex, int address, int type, byte[] data) {
        int sum = data.length + (address >> 8) + address + type;
        hex.append(String.format(":%02X%04X%02X", data.length, address, type));
        for (byte b : data) {
            hex.append(String.format("%02X", b));
            sum += b;
        }
        hex.append(String.format("%02X\r\n", -sum & 0xFF));
    }

    /** Pages to write, in order. The one with the start jump is always last. */
    List<Integer> pages() {
        List<Integer> pages = new ArrayList<>();
        for (int i = 0; i < PAGES; i++) {
            if (used[i]) {
                pages.add(i);
            }
        }
        return pages;
    }

    byte[] row(int address) {
        return Arrays.copyOfRange(flash, address, address + ROW);
    }

    byte[] page(int page) {
        return Arrays.copyOfRange(flash, page * PAGE, (page + 1) * PAGE);
    }

    private void parse(List<String> lines) throws IOException {
        long base = 0;
        boolean ended = false;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).strip();
            if (line.isEmpty()) {
                continue;
            }
            if (ended) {
                throw bad(i, "there is more after the end record");
            }
            byte[] record = decode(line, i);
            int length = record[0] & 0xFF;
            int address = (record[1] & 0xFF) << 8 | record[2] & 0xFF;
            switch (record[3]) {
                case 0 -> {
                    for (int n = 0; n < length; n++) {
                        put(base + address + n, record[4 + n], i);
                    }
                }
                case 1 -> ended = true;
                case 4 -> {
                    if (length != 2) {
                        throw bad(i, "wrong address length");
                    }
                    base = ((record[4] & 0xFFL) << 8 | record[5] & 0xFFL) << 16;
                }
                default -> throw bad(i, "unknown record type " + record[3]);
            }
        }
        if (!ended) {
            throw new IOException("The file has no end record. It may be incomplete.");
        }
    }

    private static byte[] decode(String line, int index) throws IOException {
        if (line.charAt(0) != ':' || line.length() % 2 == 0) {
            throw bad(index, "not a hex record");
        }
        byte[] record = new byte[line.length() / 2];
        int sum = 0;
        for (int i = 0; i < record.length; i++) {
            int high = Character.digit(line.charAt(1 + 2 * i), 16);
            int low = Character.digit(line.charAt(2 + 2 * i), 16);
            if (high < 0 || low < 0) {
                throw bad(index, "not a hex record");
            }
            record[i] = (byte) (high << 4 | low);
            sum += record[i];
        }
        if (record.length < 5 || record.length != (record[0] & 0xFF) + 5) {
            throw bad(index, "wrong length");
        }
        if ((sum & 0xFF) != 0) {
            throw bad(index, "wrong checksum");
        }
        return record;
    }

    private void put(long address, byte value, int index) throws IOException {
        if (address >= MAIN_FLASH && address < MAIN_FLASH + BOOTLOADER) {
            int offset = (int) (address - MAIN_FLASH);
            flash[offset] = value;
            used[offset / PAGE] = true;
        } else if (address >= MAIN_FLASH && address < MAIN_FLASH_END) {
            return; // a copy of the bootloader, which is never written
        } else if (address < BOOT_FLASH || address >= BOOT_FLASH_END) {
            throw bad(index, String.format("address %08X is not in a Bluefly", address));
        }
    }

    private void addStartJump() throws IOException {
        if (!used[0] || flash[0] == (byte) 0xFF && flash[1] == (byte) 0xFF) {
            throw new IOException("There is no firmware at the start of flash.");
        }
        for (int i = 0; i < START_JUMP.length; i++) {
            byte there = flash[START_JUMP_AT + i];
            if (there != (byte) 0xFF && there != START_JUMP[i]) {
                throw new IOException("The firmware is too large: it needs the space of the start jump.");
            }
            flash[START_JUMP_AT + i] = START_JUMP[i];
        }
        used[START_JUMP_AT / PAGE] = true;
    }

    private static IOException bad(int index, String why) {
        return new IOException("Line " + (index + 1) + ": " + why + ".");
    }
}
