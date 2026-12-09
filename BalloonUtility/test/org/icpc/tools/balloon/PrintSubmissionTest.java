package org.icpc.tools.balloon;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.printing.PrinterData;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;
import org.icpc.tools.contest.model.internal.Contest;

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
            ui.createUI(shell);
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
            LabelLayoutTest.check(!b.isPrinted() && b.getPrintedAt() == null && saved.get()==0,
                    "Must not mark printed before submission");
            release.countDown(); pump(display, b::isPrinted);
            LabelLayoutTest.check(calls.get()==1 && saved.get()==1 && b.getPrintedAt() != null,
                    "Record the time of the single successful submission");
            Balloon failure = new Balloon("test-2");
            ui.balloonPrinter = new BalloonPrinter() {
                @Override public void print(PrinterData pd, BalloonContest bc, Balloon b, String[] messages) throws Exception {
                    throw new java.awt.print.PrinterException("Expected simulated offline failure");
                }
            };
            ui.print(failure);
            javax.swing.SwingUtilities.invokeAndWait(() -> { });
            while (display.readAndDispatch()) { }
            LabelLayoutTest.check(!failure.isPrinted() && failure.getPrintedAt() == null && saved.get()==1,
                    "Failed submission must stay unprinted");
            ui.balloonPrinter = new BalloonPrinter() {
                @Override public void print(PrinterData pd, BalloonContest bc, Balloon b, String[] messages) { }
            };
            ui.print(failure); pump(display, failure::isPrinted);
            LabelLayoutTest.check(saved.get()==2, "Failed job can be retried");
            b.setPrintedAt(Instant.EPOCH);
            ui.print(b);
            pump(display, () -> !Instant.EPOCH.equals(b.getPrintedAt()));
            LabelLayoutTest.check(saved.get() == 3, "A successful reprint updates the recorded time");
            System.out.println("PASS: printer routing, pending deduplication, completion status, failure and retry");

            BalloonUtility refreshed = new BalloonUtility();
            refreshed.createUI(shell);
            refreshed.filter = null;
            refreshed.bc.setContest(new Contest());
            Balloon newBalloon = new Balloon("new-while-refreshing");
            refreshed.bc.add(newBalloon);
            refreshed.refreshTable();
            refreshed.createBalloon(newBalloon);
            LabelLayoutTest.check(refreshed.balloonTable.getItemCount() == 1,
                    "A new balloon already displayed by refresh must reuse its existing row");
            System.out.println("PASS: a refresh before the new-balloon callback preserves one row");

            List<Balloon> printJobs = new ArrayList<>();
            BalloonUtility printing = new BalloonUtility() {
                @Override protected void print(Balloon balloon) { printJobs.add(balloon); }
            };
            Shell printShell = new Shell(shell);
            try {
                printing.createUI(printShell);
                printing.filter = null;
                printing.bc.setContest(new Contest());
                Balloon restored = new Balloon("42,restored,-1,true,true", null);
                Balloon waiting = new Balloon("waiting");
                printing.bc.add(restored);
                printing.bc.add(waiting);
                printing.refreshTable();
                printing.createBalloon(waiting);
                printing.createBalloon(restored);
                LabelLayoutTest.check(printJobs.isEmpty(), "New and restored balloons must wait for manual printing");
                var printField = BalloonUtility.class.getDeclaredField("printButton");
                printField.setAccessible(true);
                Button printButton = (Button) printField.get(printing);
                printing.balloonTable.setSelection(1);
                printing.balloonTable.notifyListeners(SWT.Selection, new Event());
                LabelLayoutTest.check(printButton.isEnabled(), "A selected row can still be printed manually");
                printButton.notifyListeners(SWT.Selection, new Event());
                LabelLayoutTest.check(printJobs.equals(List.of(waiting)), "Print submits only the selected row");
                int printedColumn = BalloonContest.SORT_PRINTED;
                LabelLayoutTest.check(printing.balloonTable.getColumn(printedColumn).getText().equals("Printed")
                        && printing.balloonTable.getItem(0).getText(printedColumn).equals("Y")
                        && printing.balloonTable.getItem(0).getText(BalloonContest.SORT_PRINT_TIME).isEmpty(),
                        "Legacy records keep the printed flag and leave the unknown time blank");
                LabelLayoutTest.check(restored.save().endsWith(",true,true"),
                        "Existing records must keep both saved flags for compatibility");
                System.out.println("PASS: new and restored records require manual printing, existing records keep their status");
            } finally { printShell.dispose(); }

            printer.set(null, null);
            testManualToggle(shell, printer);
        } finally { shell.dispose(); display.dispose(); }
    }

    private static void testManualToggle(Shell parent, Field printer) throws Exception {
        Shell shell = new Shell(parent);
        CountDownLatch release = new CountDownLatch(1);
        try {
            AtomicInteger saves = new AtomicInteger();
            AtomicInteger printCalls = new AtomicInteger();
            BalloonUtility ui = new BalloonUtility();
            ui.bc = new BalloonContest() {
                @Override public void save() { saves.incrementAndGet(); }
            };
            ui.createUI(shell);
            ui.filter = null;
            ui.bc.setContest(new Contest());
            Balloon first = new Balloon("manual-1");
            Balloon second = new Balloon("manual-2");
            Balloon untouched = new Balloon("untouched");
            second.setPrinted(true);
            for (Balloon balloon : List.of(first, second, untouched)) {
                balloon.setFlags(0);
                ui.bc.add(balloon);
            }
            ui.refreshTable();

            var toggleField = BalloonUtility.class.getDeclaredField("togglePrintedButton");
            toggleField.setAccessible(true);
            Button toggle = (Button) toggleField.get(ui);
            LabelLayoutTest.check(!toggle.isEnabled(), "Toggling printed status requires a selection");
            ui.balloonTable.setSelection(new int[] { 0, 1 });
            ui.balloonTable.notifyListeners(SWT.Selection, new Event());
            LabelLayoutTest.check(toggle.isEnabled(), "Toggling must work without a selected printer");
            toggle.notifyListeners(SWT.Selection, new Event());

            LabelLayoutTest.check(first.isPrinted() && !second.isPrinted() && !untouched.isPrinted(),
                    "Reverse each selected state without changing unselected balloons");
            LabelLayoutTest.check(first.getPrintedAt() != null && second.getPrintedAt() == null
                    && first.getPrintedAt().equals(new Balloon(first.save(), null).getPrintedAt()),
                    "Record and restore the time when marked, and clear it when unmarked");
            LabelLayoutTest.check(saves.get() == 1 && toggle.isEnabled(), "Save the batch once and allow toggling again");
            var rows = ui.balloonTable.getSelection();
            LabelLayoutTest.check("Y".equals(rows[0].getText(BalloonContest.SORT_PRINTED))
                    && rows[1].getText(BalloonContest.SORT_PRINTED).isEmpty(), "Refresh both states in the printed column");
            LabelLayoutTest.check(ui.balloonTable.getSelectionCount() == 2, "Keep the selected rows");

            printer.set(null, new PrinterData("test", "explicit-test-printer"));
            ui.balloonPrinter = new BalloonPrinter() {
                @Override public void print(PrinterData pd, BalloonContest bc, Balloon b, String[] messages) {
                    printCalls.incrementAndGet();
                }
            };
            ui.createBalloon(first);
            toggle.notifyListeners(SWT.Selection, new Event());
            javax.swing.SwingUtilities.invokeAndWait(() -> { });
            LabelLayoutTest.check(!new Balloon(first.save(), null).isPrinted()
                    && new Balloon(second.save(), null).isPrinted() && saves.get() == 2 && printCalls.get() == 0,
                    "Toggling again must restore and persist both states without scheduling a job");

            ui.balloonTable.setSelection(0);
            ui.balloonPrinter = new BalloonPrinter() {
                @Override public void print(PrinterData pd, BalloonContest bc, Balloon b, String[] messages) throws Exception {
                    printCalls.incrementAndGet();
                    release.await();
                }
            };
            ui.print(first);
            pump(shell.getDisplay(), () -> printCalls.get() == 1);
            toggle.notifyListeners(SWT.Selection, new Event());
            toggle.notifyListeners(SWT.Selection, new Event());
            release.countDown();
            javax.swing.SwingUtilities.invokeAndWait(() -> { });
            while (shell.getDisplay().readAndDispatch()) { }
            LabelLayoutTest.check(!first.isPrinted() && saves.get() == 4,
                    "An earlier in-flight print must not override a manual status change");
            System.out.println("PASS: toggle mixed print states, persist changes, and preserve edits during submission");
        } finally {
            release.countDown();
            printer.set(null, null);
            shell.dispose();
        }
    }
}
