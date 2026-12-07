package org.icpc.tools.balloon;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.printing.PrinterData;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;

/** Exercises the actual SWT/AWT submission handoff with a fake printer. No device I/O. */
public class PrintSubmissionTest {
    static void pump(Display display, BooleanSupplier done) throws Exception {
        long limit = System.nanoTime() + 5_000_000_000L;
        while (!done.getAsBoolean() && System.nanoTime() < limit) {
            while (display.readAndDispatch()) { }
            Thread.sleep(10);
        }
        LabelLayoutTest.check(done.getAsBoolean(), "Timed out waiting for UI print completion");
    }
    public static void main(String[] args) throws Exception {
        Display display = new Display();
        Shell shell = new Shell(display);
        try {
            BalloonUtility ui = new BalloonUtility() {
                @Override protected void updateBalloon(Balloon b) { }
            };
            ui.balloonTable = new Table(shell, SWT.NONE);
            AtomicInteger saved = new AtomicInteger();
            ui.bc = new BalloonContest() { @Override public void save() { saved.incrementAndGet(); } };
            var printer = BalloonUtility.class.getDeclaredField("printerData"); printer.setAccessible(true);
            printer.set(null, new PrinterData("test", "explicit-test-printer"));
            CountDownLatch release = new CountDownLatch(1);
            AtomicInteger calls = new AtomicInteger();
            ui.balloonPrinter = new BalloonPrinter() {
                @Override public void print(PrinterData pd, BalloonContest bc, Balloon b, String[] messages) throws Exception {
                    LabelLayoutTest.check(pd.name.equals("explicit-test-printer"), "Selected printer forwarded");
                    calls.incrementAndGet(); release.await();
                }
            };
            Balloon b = new Balloon("test-1");
            ui.print(b); ui.print(b);
            pump(display, () -> calls.get() > 0);
            LabelLayoutTest.check(!b.isPrinted() && saved.get()==0, "Must not mark printed before submission");
            release.countDown(); pump(display, b::isPrinted);
            LabelLayoutTest.check(calls.get()==1 && saved.get()==1, "One pending job only");
            Balloon failure = new Balloon("test-2");
            ui.balloonPrinter = new BalloonPrinter() {
                @Override public void print(PrinterData pd, BalloonContest bc, Balloon b, String[] messages) throws Exception {
                    throw new java.awt.print.PrinterException("Expected simulated offline failure");
                }
            };
            ui.print(failure);
            javax.swing.SwingUtilities.invokeAndWait(() -> { });
            while (display.readAndDispatch()) { }
            LabelLayoutTest.check(!failure.isPrinted() && saved.get()==1, "Failed submission must stay unprinted");
            ui.balloonPrinter = new BalloonPrinter() {
                @Override public void print(PrinterData pd, BalloonContest bc, Balloon b, String[] messages) { }
            };
            ui.print(failure); pump(display, failure::isPrinted);
            LabelLayoutTest.check(saved.get()==2, "Failed job can be retried");
            System.out.println("PASS: printer routing, pending deduplication, completion status, failure and retry");
        } finally { shell.dispose(); display.dispose(); }
    }
}
