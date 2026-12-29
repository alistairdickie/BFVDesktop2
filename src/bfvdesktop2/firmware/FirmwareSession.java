package bfvdesktop2.firmware;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Keeps a vario in firmware mode, where its bootloader can read and write the
 * firmware. When the session ends, the vario starts its firmware by itself.
 *
 * Runs on its own thread, and listener calls come from that thread.
 */
public final class FirmwareSession {

    private static final int KEEP_ALIVE_MS = 250; // the bootloader waits 1 s

    public interface Listener {
        /** The vario is in firmware mode, and nothing is being done. */
        void ready();

        void progress(String doing, int percent);

        /** A copy of the firmware was saved. ready() follows. */
        void copied(Path file);

        /** The vario has left firmware mode, or never entered it. */
        void ended(End how, String problem);
    }

    public enum End {
        CLOSED, UPDATED, FAILED,
        /** Failed after writing began, so the vario has no complete firmware. */
        INCOMPLETE
    }

    private interface Job {
        /** Returns false to end the session. */
        boolean run(Bootloader bootloader) throws IOException;
    }

    private final String port;
    private final int baud;
    private final boolean restart;
    private final Listener listener;
    private final LinkedBlockingQueue<Job> jobs = new LinkedBlockingQueue<>();
    private volatile boolean closed;
    private End end = End.FAILED;

    /**
     * @param baud    the speed the vario's firmware is using
     * @param restart true to restart a vario that is on; otherwise the user must turn it on
     */
    public FirmwareSession(String port, int baud, boolean restart, Listener listener) {
        this.port = port;
        this.baud = baud;
        this.restart = restart;
        this.listener = listener;
    }

    public void start() {
        new Thread(this::run, "firmware").start(); // not a daemon: closing the app must not cut off a write
    }

    /** Leave firmware mode, once any job is done. */
    public void close() {
        closed = true;
    }

    /** Write and check firmware, then end the session. */
    public void update(FirmwareImage image) {
        jobs.add(bootloader -> {
            write(bootloader, image);
            return false;
        });
    }

    /** Save the vario's firmware, with its settings, to a file. */
    public void copyTo(Path file) {
        jobs.add(bootloader -> {
            byte[] flash = new byte[FirmwareImage.BOOTLOADER];
            for (int page = 0; page < FirmwareImage.PAGES; page++) {
                listener.progress("Reading the firmware", 100 * page / FirmwareImage.PAGES);
                System.arraycopy(bootloader.readPage(page), 0, flash, page * FirmwareImage.PAGE, FirmwareImage.PAGE);
            }
            FirmwareImage.save(flash, file);
            listener.copied(file);
            return true;
        });
    }

    private void run() {
        String problem = null;
        try (Bootloader bootloader = new Bootloader(port, baud)) {
            if (restart) {
                bootloader.restart();
            }
            if (bootloader.awaitStart(() -> closed)) {
                listener.ready();
                doJobs(bootloader);
            } else {
                end = End.CLOSED;
            }
        } catch (IOException e) {
            problem = e.getMessage();
        } catch (RuntimeException e) {
            problem = e.toString();
        }
        listener.ended(end, problem);
    }

    private void doJobs(Bootloader bootloader) throws IOException {
        while (!closed) {
            Job job = nextJob();
            if (job == null) {
                bootloader.keepListening();
            } else if (job.run(bootloader)) {
                listener.ready();
            } else {
                return;
            }
        }
        end = End.CLOSED;
    }

    private Job nextJob() {
        try {
            return jobs.poll(KEEP_ALIVE_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            return null; // nothing interrupts this thread
        }
    }

    /**
     * The first write makes the bootloader erase the start jump, which is on the
     * last page. That page is written only after all others have been read back
     * and are right. So if this stops partway there is no start jump, and the
     * bootloader keeps listening instead of starting incomplete firmware.
     */
    private void write(Bootloader bootloader, FirmwareImage image) throws IOException {
        List<Integer> pages = image.pages();
        List<Integer> body = pages.subList(0, pages.size() - 1);
        int last = pages.get(pages.size() - 1);
        int steps = 2 * pages.size();
        int done = 0;
        end = End.INCOMPLETE;
        for (int page : body) {
            listener.progress("Writing the firmware", 100 * done++ / steps);
            bootloader.writePage(page, image.page(page));
        }
        for (int page : body) {
            listener.progress("Checking the firmware", 100 * done++ / steps);
            verify(bootloader, image, page);
        }
        bootloader.writePage(last, image.page(last));
        verify(bootloader, image, last);
        end = End.UPDATED;
        listener.progress("Finishing", 100);
        try {
            bootloader.finish();
        } catch (IOException e) {
            // the firmware is complete, and starts without this too
        }
    }

    private static void verify(Bootloader bootloader, FirmwareImage image, int page) throws IOException {
        if (!Arrays.equals(bootloader.readPage(page), image.page(page))) {
            throw new IOException("Page " + page + " is not what was written.");
        }
    }
}
