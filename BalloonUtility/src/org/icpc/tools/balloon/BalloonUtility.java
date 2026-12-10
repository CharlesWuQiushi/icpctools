package org.icpc.tools.balloon;

import java.awt.Taskbar;
import java.awt.Taskbar.Feature;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.prefs.Preferences;

import javax.imageio.ImageIO;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.eclipse.swt.SWT;
import org.eclipse.swt.events.SelectionAdapter;
import org.eclipse.swt.events.SelectionEvent;
import org.eclipse.swt.events.ShellAdapter;
import org.eclipse.swt.events.ShellEvent;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.printing.PrintDialog;
import org.eclipse.swt.printing.Printer;
import org.eclipse.swt.printing.PrinterData;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Group;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Link;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.MessageBox;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Spinner;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;
import org.eclipse.swt.widgets.TableItem;
import org.icpc.tools.client.core.BasicClient;
import org.icpc.tools.client.core.IConnectionListener;
import org.icpc.tools.contest.Trace;
import org.icpc.tools.contest.model.ContestUtil;
import org.icpc.tools.contest.model.IContest;
import org.icpc.tools.contest.model.IContestListener;
import org.icpc.tools.contest.model.IInfo;
import org.icpc.tools.contest.model.IJudgement;
import org.icpc.tools.contest.model.IJudgementType;
import org.icpc.tools.contest.model.IProblem;
import org.icpc.tools.contest.model.IState;
import org.icpc.tools.contest.model.ISubmission;
import org.icpc.tools.contest.model.ITeam;
import org.icpc.tools.contest.model.feed.ContestAPIHelper;
import org.icpc.tools.contest.model.feed.ContestSource;
import org.icpc.tools.contest.model.feed.ContestSource.ConnectionState;
import org.icpc.tools.contest.model.feed.ContestSource.ContestSourceListener;
import org.icpc.tools.contest.model.feed.RESTContestSource;
import org.icpc.tools.contest.model.internal.Contest;
import org.icpc.tools.contest.model.util.ArgumentParser;
import org.icpc.tools.contest.model.util.ArgumentParser.OptionParser;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

public class BalloonUtility {
	private static final String PREF_ID = "org.icpc.tools.balloon";
	private static final String PREF_FILTER = "filter";
	private static final String PREF_PRINTER = "printer";
	private static final String PREF_MESSAGES = "messages";
	private static final String PREF_MESSAGES_SEPARATOR = "###";
	private static final String PREF_PROBLEM_UUID = "problem-uuid";

	private static final SimpleDateFormat SDF = new SimpleDateFormat();
	private static final DateTimeFormatter PRINT_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
			.withZone(ZoneId.systemDefault());
	private static final NumberFormat nf = NumberFormat.getInstance();

	private static Preferences balloonPrefs = new PropertiesPreferences(PREF_ID);

	private String[] messages = null;

	static {
		nf.setMaximumFractionDigits(2);
		nf.setMinimumFractionDigits(2);
	}

	protected BalloonContest bc = new BalloonContest();

	protected Label contestNameLabel;
	protected Label contestStartLabel;
	protected Label contestLengthLabel;
	protected Label contestTimeLabel;
	protected Label selectionLabel;
	protected Label connectionLabel;

	protected Button showPrintedButton;
	protected Button showUnprintedButton;
	protected Button encouragementButton;
	protected Spinner encouragementLimit;
	private boolean tableRefreshPending;
	private Button previewButton;
	private Button printButton;
	private Button togglePrintedButton;

	private static PrinterData printerData;
	protected Link filterLink;
	protected List<String> filter; // null = all, empty = none
	protected BalloonPrinter balloonPrinter = new BalloonPrinter();
	protected MenuItem printSummary;
	protected long nanoTimeDelta = System.currentTimeMillis() * 1_000_000L - System.nanoTime();

	protected Table balloonTable;
	protected int sortColumn = -1;
	protected boolean sortIncreasing;
	protected ContestSource contestSource;


	protected BalloonUtility() {
		// do nothing
	}

	protected void createUI(Shell shell) {
		createMenu(shell);

		shell.setLayout(new GridLayout());

		Composite comp = new Composite(shell, SWT.NONE);
		GridData data = new GridData(SWT.FILL, SWT.FILL, true, true);
		comp.setLayoutData(data);

		comp.setLayout(new GridLayout(2, true));

		createUI(comp);

		shell.pack();
		shell.setSize(Math.min(1150, shell.getMonitor().getClientArea().width), 650);

		String messagesPref = getPreferences().get(PREF_MESSAGES, null);
		if (messagesPref != null)
			messages = messagesPref.split(PREF_MESSAGES_SEPARATOR);
		if (messages == null || messages.length != 4)
			messages = BalloonPrinter.DEFAULT_MESSAGES.clone();
	}

	protected void createUI(final Composite parent) {
		createContestInfoUI(parent);
		createBalloonUI(parent);
	}

	private void createBalloonUI(final Composite parent) {
		Group problemGroup = new Group(parent, SWT.NONE);
		problemGroup.setText("Balloons");
		GridData data = new GridData(SWT.FILL, SWT.FILL, true, true);
		data.horizontalSpan = 2;
		problemGroup.setLayoutData(data);

		problemGroup.setLayout(new GridLayout(3, false));

		filter = parseRoomFilter(getPreferences().get(PREF_FILTER, null));

		Composite filters = new Composite(problemGroup, SWT.NONE);
		data = new GridData(SWT.FILL, SWT.CENTER, true, false);
		data.horizontalSpan = 3;
		filters.setLayoutData(data);
		GridLayout filtersLayout = new GridLayout(7, false);
		filtersLayout.marginHeight = 0;
		filtersLayout.marginWidth = 0;
		filters.setLayout(filtersLayout);

		Label label = new Label(filters, SWT.NONE);
		label.setText("Filter by room:");
		label.setLayoutData(new GridData(GridData.BEGINNING, SWT.CENTER, false, false));

		filterLink = new Link(filters, SWT.NONE);
		updateFilterLabel();
		filterLink.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

		filterLink.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				filterLink.getDisplay().asyncExec(new Runnable() {
					@Override
					public void run() {
						createFilterPopup();
					}
				});
			}
		});

		showPrintedButton = new Button(filters, SWT.CHECK);
		showPrintedButton.setText("Show Printed");
		showPrintedButton.setSelection(true);
		showPrintedButton.addListener(SWT.Selection, event -> refreshTable());

		showUnprintedButton = new Button(filters, SWT.CHECK);
		showUnprintedButton.setText("Show Unprinted");
		showUnprintedButton.setSelection(true);
		showUnprintedButton.addListener(SWT.Selection, event -> refreshTable());

		encouragementButton = new Button(filters, SWT.CHECK);
		encouragementButton.setText("Encouragement Balloons");
		encouragementButton.setToolTipText("After the freeze, show balloons for each team's first K solved problems");

		new Label(filters, SWT.NONE).setText("K");
		encouragementLimit = new Spinner(filters, SWT.BORDER);
		encouragementLimit.setMaximum(Integer.MAX_VALUE);
		encouragementLimit.setSelection(1);
		encouragementLimit.setEnabled(false);
		GridData limitData = new GridData(SWT.BEGINNING, SWT.CENTER, false, false);
		limitData.widthHint = 48;
		encouragementLimit.setLayoutData(limitData);
		encouragementLimit.addListener(SWT.Modify, event -> {
			if (encouragementButton.getSelection())
				refreshTable();
		});
		encouragementButton.addListener(SWT.Selection, event -> {
			encouragementLimit.setEnabled(encouragementButton.getSelection());
			refreshTable();
		});

		balloonTable = new Table(problemGroup, SWT.FULL_SELECTION | SWT.BORDER | SWT.H_SCROLL | SWT.V_SCROLL | SWT.MULTI);
		data = new GridData(SWT.FILL, SWT.FILL, true, true);
		data.widthHint = 900;
		data.heightHint = 500;
		data.horizontalSpan = 2;
		balloonTable.setLayoutData(data);
		balloonTable.setHeaderVisible(true);
		balloonTable.setLinesVisible(true);

		createColumn("#", 45, SWT.RIGHT, 0);
		createColumn("Sub.", 45, SWT.RIGHT, 1);
		createColumn("Problem", 100, SWT.LEFT, 2);
		createColumn("Name", 110, SWT.LEFT, BalloonContest.SORT_NAME);
		createColumn("School", 245, SWT.LEFT, BalloonContest.SORT_SCHOOL);
		createColumn("Seat", 90, SWT.LEFT, BalloonContest.SORT_SEAT);
		createColumn("Time", 60, SWT.LEFT, 6);
		createColumn("Firsts", 60, SWT.LEFT, 7);
		createColumn("Printed", 70, SWT.LEFT, 8);
		createColumn("Print Time", 150, SWT.LEFT, BalloonContest.SORT_PRINT_TIME);

		Composite printActions = new Composite(problemGroup, SWT.NONE);
		printActions.setLayoutData(new GridData(SWT.FILL, SWT.TOP, false, false));
		GridLayout actionsLayout = new GridLayout(1, false);
		actionsLayout.marginWidth = 0;
		actionsLayout.marginHeight = 0;
		printActions.setLayout(actionsLayout);

		final Button preview = SWTUtil.createButton(printActions, "Print Preview...");
		previewButton = preview;
		preview.setEnabled(false);
		((GridData) preview.getLayoutData()).horizontalAlignment = SWT.FILL;
		preview.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				TableItem[] tis = balloonTable.getSelection();
				if (tis == null || tis.length == 0)
					return;

				for (TableItem ti : tis) {
					Balloon b = (Balloon) ti.getData();
					try {
						BalloonPrinter previewPrinter = new BalloonPrinter();
						previewPrinter.printPreview(preview.getShell(), bc, b, messages);
					} catch (Exception e) {
						ErrorHandler.error("Error in print preview", e);
					}
				}
			}
		});

		final Button print = SWTUtil.createButton(printActions, "Print");
		printButton = print;
		print.setEnabled(false);
		((GridData) print.getLayoutData()).horizontalAlignment = SWT.FILL;
		print.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				TableItem[] tis = balloonTable.getSelection();
				if (tis == null || tis.length == 0)
					return;

				for (TableItem ti : tis)
					print((Balloon) ti.getData());
			}
		});

		togglePrintedButton = SWTUtil.createButton(printActions, "Toggle Printed");
		((GridData) togglePrintedButton.getLayoutData()).horizontalAlignment = SWT.FILL;
		togglePrintedButton.setToolTipText("Reverse the printed status of each selected balloon");
		togglePrintedButton.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				toggleSelectionPrinted();
			}
		});

		selectionLabel = new Label(problemGroup, SWT.NONE);
		selectionLabel.setAlignment(SWT.RIGHT);
		data = new GridData(SWT.FILL, SWT.CENTER, true, false);
		data.horizontalSpan = 2;
		selectionLabel.setLayoutData(data);

		connectionLabel = new Label(problemGroup, SWT.NONE);
		connectionLabel.setAlignment(SWT.CENTER);
		connectionLabel.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, false, false));

		balloonTable.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				updateSelectionLabel();
			}
		});
		updateSelectionLabel();
	}

	protected void createColumn(String name, int width, int align, final int col) {
		TableColumn column = new TableColumn(balloonTable, SWT.NONE);
		column.setText(name);
		column.setWidth(width);
		column.setAlignment(align);
		column.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				sort(col);
			}
		});
	}

	protected void updateSelectionLabel() {
		int sel = balloonTable.getSelectionCount();
		previewButton.setEnabled(sel > 0);
		printButton.setEnabled(sel > 0 && printerData != null);
		togglePrintedButton.setEnabled(sel > 0);
		if (printSummary != null)
			printSummary.setEnabled(sel > 0 && printerData != null);
		selectionLabel.setText(sel + " of " + balloonTable.getItemCount() + " balloons");
	}

	private void toggleSelectionPrinted() {
		TableItem[] selection = balloonTable.getSelection();
		if (selection.length == 0)
			return;
		Instant markedAt = Instant.now();
		for (TableItem item : selection) {
			Balloon balloon = (Balloon) item.getData();
			balloon.setPrintedAt(balloon.isPrinted() ? null : markedAt);
			pendingPrints.computeIfPresent(balloon.getId(), (id, manuallyChanged) -> true);
		}
		bc.save();
		refreshTable();
	}

    // Accessed on the SWT thread. The value records whether the operator changed the status during submission.
    private final Map<Integer, Boolean> pendingPrints = new HashMap<>();

    protected void print(Balloon b) {
        if (printerData == null || pendingPrints.putIfAbsent(b.getId(), false) != null) return;
        final PrinterData selectedPrinter = printerData;
        final org.eclipse.swt.widgets.Display display = balloonTable.getDisplay();
        javax.swing.SwingUtilities.invokeLater(() -> {
            Exception failure = null;
            try { balloonPrinter.print(selectedPrinter, bc, b, messages); }
            catch (Exception e) { failure = e; }
            final Exception result = failure;
            final Instant submittedAt = result == null ? Instant.now() : null;
            display.asyncExec(() -> {
                boolean manuallyChanged = Boolean.TRUE.equals(pendingPrints.remove(b.getId()));
                if (result != null) {
                    ErrorHandler.error("Error submitting balloon print job", result);
                    return;
                }
                if (!manuallyChanged) {
                    b.setPrintedAt(submittedAt);
                    bc.save();
                    if (!balloonTable.isDisposed()) {
                        if (sortColumn == BalloonContest.SORT_PRINT_TIME) {
                            refreshTable();
                        } else {
                            updateBalloon(b);
                            updateSelectionLabel();
                        }
                    }
                }
            });
        });
    }

	protected boolean isRunFromRoom(Balloon b) {
		if (filter == null)
			return true;

		if (filter.isEmpty())
			return false;

		IContest contest = bc.getContest();
		if (contest == null)
			return false;

		ISubmission submission = contest.getSubmissionById(b.getSubmissionId());
		if (submission == null)
			return false;

		ITeam team = contest.getTeamById(submission.getTeamId());
		String room = BalloonContest.getRoom(team);
		return room != null && filter.contains(room);
	}

	private boolean matchesPrintFilter(Balloon balloon) {
		return balloon.isPrinted() ? showPrintedButton.getSelection() : showUnprintedButton.getSelection();
	}

	private boolean isBalloonVisible(Balloon balloon) {
		return matchesPrintFilter(balloon) && isRunFromRoom(balloon);
	}

	protected void createBalloon(Balloon b) {
		if (!isRunFromRoom(b))
			return;
		if (encouragementButton.getSelection()) {
			queueEncouragementRefresh();
		} else if (matchesPrintFilter(b)) {
			if (sortColumn >= 0) {
				refreshTable();
			} else {
				TableItem ti = findBalloonRow(b);
				if (ti == null)
					ti = new TableItem(balloonTable, SWT.NONE);
				updateTableItem(ti, b);
				updateSelectionLabel();
			}
		}
		bc.updateFlags(this::updateBalloon);
	}

	protected void updateOnJudgement(IContest contest, final IJudgement sj) {
		// ignore when UI is exiting
		if (balloonTable.isDisposed())
			return;

		// ignore any judgements that aren't solved
		IJudgementType jt = contest.getJudgementTypeById(sj.getJudgementTypeId());
		if (jt == null || !jt.isSolved())
			return;

		// ignore hidden teams (this won't happen unless running as an admin)
		String sId = sj.getSubmissionId();
		ISubmission submission = contest.getSubmissionById(sId);
		if (submission != null) {
			ITeam team = contest.getTeamById(submission.getTeamId());
			if (team != null && contest.isTeamHidden(team))
				return;
		}

		// ignore if the problem has already been solved
		Balloon[] balloons = bc.getBalloons();
		for (Balloon b : balloons) {
			if (b.getSubmissionId().equals(sId))
				continue;
			ISubmission s2 = contest.getSubmissionById(b.getSubmissionId());
			if (submission != null && s2 != null && s2.getTeamId().equals(submission.getTeamId())
					&& s2.getProblemId().equals(submission.getProblemId())) {
				Trace.trace(Trace.INFO, "Submission for problem already solved: " + b.getSubmissionId() + ", " + sId);
				return;
			}
		}

		// ignore if a balloon has already been given for a problem with the same UUID
		if (submission != null && !getPreferences().getBoolean(PREF_PROBLEM_UUID, false)) {
			IProblem[] problems = contest.getProblems();
			String pId = submission.getProblemId();
			String pUUID = null;

			// find problem uuid
			for (IProblem p : problems) {
				if (p.getId().equals(pId))
					pUUID = p.getUUID();
			}
			if (pUUID != null) {
				// a UUID exists - check if there is another problem with the same UUID
				for (IProblem p : problems) {
					if (!p.getId().equals(pId) && pUUID.equals(p.getUUID())) {
						// check if the team already has a correct submission to this problem
						ISubmission[] subs = contest.getSubmissions();
						for (ISubmission s : subs) {
							if (s.getTeamId().equals(submission.getTeamId()) && s.getProblemId().equals(p.getId())
									&& contest.isSolved(s)) {
								Trace.trace(Trace.INFO, "Duplicate UUID ignored: " + sId);
								return;
							}
						}
					}
				}
			}
		}

		bc.setContest(contest);
		final boolean exists = bc.getBalloon(sId) != null;
		if (!exists) {
			Balloon b = new Balloon(sId);
			bc.add(b);
			bc.save();
		}

		balloonTable.getDisplay().asyncExec(new Runnable() {
			@Override
			public void run() {
				if (balloonTable.isDisposed())
					return;

				Balloon b = bc.getBalloon(sId);
				if (exists)
					updateBalloon(b);
				else
					createBalloon(b);
			}
		});
	}

	protected void updateBalloon(Balloon b) {
		if (encouragementButton.getSelection()) {
			queueEncouragementRefresh();
			return;
		}
		TableItem ti = findBalloonRow(b);
		boolean visible = isBalloonVisible(b);
		if (ti == null || !visible) {
			if (visible || ti != null)
				refreshTable();
			return;
		}
		String previousSortValue = sortColumn < 0 ? null : ti.getText(sortColumn);
		updateTableItem(ti, b);
		if (previousSortValue != null && !previousSortValue.equals(ti.getText(sortColumn)))
			refreshTable();
	}

	private TableItem findBalloonRow(Balloon b) {
		for (TableItem ti : balloonTable.getItems()) {
			if (b.equals(ti.getData()))
				return ti;
		}
		return null;
	}

	private static String getLabelColor(IProblem p) {
		if (p == null)
			return "";
		if (p.getColor() == null)
			return p.getLabel();
		return p.getLabel() + " (" + p.getColor() + ")";
	}

	protected void updateTableItem(TableItem ti, Balloon b) {
		synchronized (balloonTable) {
			// #, problem, team, time, status
			ti.setData(b);
			Instant printedAt = b.getPrintedAt();
			String[] text = new String[] { (b.getId()) + "", b.getSubmissionId() + "", "", "", "", "", "", b.getStatus(),
					b.isPrinted() ? "Y" : "", printedAt == null ? "" : PRINT_TIME_FORMAT.format(printedAt) };
			IContest contest = bc.getContest();
			if (contest != null) {
				ISubmission submission = contest.getSubmissionById(b.getSubmissionId());
				if (submission != null) {
					IProblem problem = contest.getProblemById(submission.getProblemId());
					String tId = submission.getTeamId();
					text[2] = getLabelColor(problem);

					ITeam team = contest.getTeamById(tId);
					if (team != null) {
						text[BalloonContest.SORT_NAME] = team.getActualDisplayName();
						text[BalloonContest.SORT_SCHOOL] = BalloonContest.getSchoolName(contest, team);
						text[BalloonContest.SORT_SEAT] = BalloonContest.getSeatLabel(team);
					}
					text[6] = ContestUtil.getTime(submission.getContestTime());
				}
			}
			ti.setText(text);
		}
	}

	private void sort(int i) {
		if (sortColumn != i) {
			sortColumn = i;
			sortIncreasing = true;
		} else
			sortIncreasing = !sortIncreasing;

		balloonTable.setSortColumn(balloonTable.getColumn(sortColumn));
		balloonTable.setSortDirection(sortIncreasing ? SWT.UP : SWT.DOWN);
		refreshTable();
	}

	private void createContestInfoUI(final Composite parent) {
		Group contestGroup = new Group(parent, SWT.NONE);
		GridData data = new GridData(SWT.FILL, SWT.BEGINNING, true, false);
		data.horizontalSpan = 2;
		contestGroup.setLayoutData(data);

		GridLayout layout = new GridLayout(4, false);
		contestGroup.setLayout(layout);

		Label label = new Label(contestGroup, SWT.NONE);
		label.setText("Name:");
		label.setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false));

		contestNameLabel = new Label(contestGroup, SWT.NONE);
		contestNameLabel.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

		label = new Label(contestGroup, SWT.NONE);
		label.setText("Start time:");
		label.setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false));

		contestStartLabel = new Label(contestGroup, SWT.NONE);
		contestStartLabel.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

		label = new Label(contestGroup, SWT.NONE);
		label.setText("Duration:");
		label.setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false));

		contestLengthLabel = new Label(contestGroup, SWT.NONE);
		contestLengthLabel.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

		label = new Label(contestGroup, SWT.NONE);
		label.setText("Contest time:");
		label.setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false));

		contestTimeLabel = new Label(contestGroup, SWT.NONE);
		contestTimeLabel.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

		Thread t = new Thread("Time thread") {
			@Override
			public void run() {
				try {
					Thread.sleep(4000);
				} catch (Exception e) {
					// ignore
				}
				while (true && !contestTimeLabel.isDisposed()) {
					contestTimeLabel.getDisplay().syncExec(new Runnable() {
						@Override
						public void run() {
							try {
								contestTimeLabel.setText(getContestTime(bc.getContest()));
							} catch (Exception e) {
								// ignore
							}
						}
					});

					try {
						Thread.sleep(300);
					} catch (Exception e) {
						// ignore
					}
				}
			}
		};
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		t.start();
	}

	protected void connectToContest() {
		boolean[] promptedForLoad = new boolean[] { false };

		IContestListener listener = (contest, e, d) -> {
			switch (e.getType()) {
				case CONTEST, STATE, SUBMISSION, JUDGEMENT, JUDGEMENT_TYPE -> runAsync(this::queueEncouragementRefresh);
				case TEAM, ORGANIZATION -> runAsync(this::queueTableRefresh);
				default -> { }
			}
			if (e instanceof IJudgement) {
				IJudgement sj = (IJudgement) e;
				List<String> list = sj.validate(contest);
				if (list != null)
					Trace.trace(Trace.WARNING,
							"Submission judgement " + sj.getId() + " is not valid. Run \"eventFeed --validate\" for details");

				updateOnJudgement(contest, sj);
			} else if (e instanceof IInfo) {
				if (!promptedForLoad[0] && BalloonFileUtil.saveFileExists(contest)) {
					promptedForLoad[0] = true;
					balloonTable.getDisplay().syncExec(new Runnable() {
						@Override
						public void run() {
							Shell shell = balloonTable.getShell();
							MessageBox dialog = new MessageBox(shell, SWT.ICON_QUESTION | SWT.YES | SWT.NO);
							dialog.setText(shell.getText());
							dialog.setMessage(
									"Balloon data was found from the last time you connected to this contest. Do you want to reload it?");
							if (dialog.open() != SWT.YES)
								return;

							bc.load();
							refreshTable();
						}
					});
				}

				runAsync(() -> {
					String name = contest.getName();
					if (name != null)
						contestNameLabel.setText(name);
					else
						contestNameLabel.setText("unknown");
					contestStartLabel.setText(ContestUtil.formatStartTime(contest));
					contestLengthLabel.setText(ContestUtil.formatDuration(contest.getDuration()));
				});
			}
		};

		final Color RED = connectionLabel.getDisplay().getSystemColor(SWT.COLOR_RED);
		final Color BLACK = connectionLabel.getForeground();
		contestSource.addListener(new ContestSourceListener() {
			@Override
			public void stateChanged(final ConnectionState state) {
				runAsync(() -> {
					if (ConnectionState.FAILED == state || ConnectionState.RECONNECTING == state)
						connectionLabel.setForeground(RED);
					else {
						connectionLabel.setForeground(BLACK);
						// Also refresh the table to update the table with existing balloons
						balloonTable.getDisplay().syncExec(new Runnable() {
							@Override
							public void run() {
								refreshTable();
							}
						});
					}
					connectionLabel.setText(ContestSource.getStateLabel(state));
				});
			}
		});

		Contest contest = contestSource.loadContest(listener);
		bc.setContest(contest);

		if (contestSource instanceof RESTContestSource) {
			RESTContestSource restContestSource = (RESTContestSource) contestSource;

			if (restContestSource.isCDS()) {
				BasicClient client = new BasicClient(restContestSource, "Balloon") {
					byte[] icon = null;

					@Override
					protected void handleTime() {
						BalloonUtility.this.nanoTimeDelta = super.nanoTimeDelta;
					}

					@Override
					protected void clientsChanged(Client[] clients2) {
						sendInfoUpdate();
					}

					@Override
					public void sendInfoUpdate() {
						try {
							sendInfoUpdate(null, 0, getImageBytes());
						} catch (Exception e) {
							Trace.trace(Trace.ERROR, "Could not send image");
						}
					}

					private byte[] getImageBytes() throws IOException {
						if (icon != null)
							return icon;

						InputStream in = BalloonUtility.class.getResourceAsStream("/images/balloonIcon.png");
						ByteArrayOutputStream bout = new ByteArrayOutputStream();
						byte[] buffer = new byte[8192];
						int n = in.read(buffer);
						while (n != -1) {
							bout.write(buffer, 0, n);
							n = in.read(buffer);
						}
						icon = bout.toByteArray();

						return icon;
					}
				};
				client.addListener(new IConnectionListener() {
					@Override
					public void connectionStateChanged(boolean connected) {
						client.sendInfoUpdate();
					}
				});
				client.connect();
			}
		}
		/*runAsync(new Runnable() {
			@Override
			public void run() {
				balloonTable.setEnabled(true);
			}
		});*/
	}

	static List<String> parseRoomFilter(String pref) {
		if (pref == null)
			return null;
		if (pref.isEmpty())
			return new ArrayList<>();

		List<String> rooms = Arrays.stream(pref.split("\\|")).map(BalloonContest::roomNumber)
				.filter(room -> room != null).distinct().toList();
		return rooms.isEmpty() ? null : new ArrayList<>(rooms);
	}

	private void updateFilterPref() {
		Preferences prefs = getPreferences();
		if (filter == null) {
			prefs.remove(PREF_FILTER);
		} else {
			StringBuilder sb = new StringBuilder();
			boolean first = true;
			for (String s : filter) {
				if (!first) {
					sb.append("|");
				}
				sb.append(s);

				first = false;
			}
			prefs.put(PREF_FILTER, sb.toString());
		}

		try {
			prefs.sync();
		} catch (Exception e) {
			ErrorHandler.error("Error saving preferences", e);
		}

		updateFilterLabel();
		refreshTable();
	}

	private void updateFilterLabel() {
		String label = "?";
		if (filter == null)
			label = "All";
		else if (filter.isEmpty())
			label = "None";
		else if (filter.size() == 1)
			label = filter.get(0);
		else if (filter.size() > 1)
			label = filter.size() + " rooms";
		filterLink.setText("<a>" + label + "...</a>");
	}

	private void changeRoom(String name, boolean add) {
		if (!add) {
			if (filter == null) {
				filter = new ArrayList<>();
				IContest contest = bc.getContest();
				if (contest != null)
					filter.addAll(BalloonContest.getContestRooms(contest));
			}
			filter.remove(name);
		} else {
			if (filter == null)
				filter = new ArrayList<>();
			filter.add(name);
		}
		updateFilterPref();
	}

	private void createFilterPopup() {
		final Shell shell = new Shell(filterLink.getShell(), SWT.TOOL | SWT.NO_TRIM | SWT.ON_TOP | SWT.BORDER);

		GridLayout layout = new GridLayout(2, true);
		layout.marginHeight = 5;
		layout.marginWidth = 5;
		shell.setLayout(layout);

		IContest contest = bc.getContest();
		List<String> rooms = contest == null ? List.of() : BalloonContest.getContestRooms(contest);
		for (String name : rooms) {
			Button button = new Button(shell, SWT.CHECK);
			button.setText(name);
			button.setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, true, false, 2, 1));
			button.setSelection(filter == null || filter.contains(name));
			button.addSelectionListener(new SelectionAdapter() {
				@Override
				public void widgetSelected(SelectionEvent event) {
					changeRoom(name, button.getSelection());
				}
			});
		}

		if (rooms.isEmpty()) {
			Label label = new Label(shell, SWT.NONE);
			label.setText("No numbered rooms found");
			label.setLayoutData(new GridData(GridData.BEGINNING, GridData.CENTER, true, false, 2, 1));
		}
		if (!rooms.isEmpty() || filter != null) {
			Button none = new Button(shell, SWT.PUSH);
			none.setEnabled(!rooms.isEmpty());
			none.setLayoutData(new GridData(GridData.FILL, GridData.CENTER, true, false));
			none.setText("Select None");
			none.addSelectionListener(new SelectionAdapter() {
				@Override
				public void widgetSelected(SelectionEvent event) {
					filter = new ArrayList<>();
					updateFilterPref();
					for (var child : shell.getChildren()) {
						if (child instanceof Button check && (check.getStyle() & SWT.CHECK) != 0)
							check.setSelection(false);
					}
				}
			});

			Button all = new Button(shell, SWT.PUSH);
			all.setLayoutData(new GridData(GridData.FILL, GridData.CENTER, true, false));
			all.setText("Select All");
			all.addSelectionListener(new SelectionAdapter() {
				@Override
				public void widgetSelected(SelectionEvent event) {
					shell.close();
					filter = null;
					updateFilterPref();
				}
			});
		}

		shell.pack();

		Point p = filterLink.getParent().toDisplay(filterLink.getLocation());
		p.y += filterLink.getSize().y;

		final Display display = shell.getDisplay();
		Rectangle r = display.getBounds();
		if (p.y + shell.getSize().y > r.y + r.height)
			p.y = Math.max(r.y, r.y + r.height - shell.getSize().y);

		shell.setLocation(p);
		shell.setVisible(true);
		shell.setFocus();

		shell.addShellListener(new ShellAdapter() {
			@Override
			public void shellDeactivated(ShellEvent event) {
				display.asyncExec(new Runnable() {
					@Override
					public void run() {
						if (!shell.isDisposed()) {
							shell.close();
						}
					}
				});
			}
		});

		while (!shell.isDisposed() && shell.isVisible()) {
			if (!display.readAndDispatch())
				display.sleep();
		}
		if (!shell.isDisposed())
			shell.dispose();
	}

	protected static Document readDocument(InputStream in) {
		try {
			DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
			DocumentBuilder parser = factory.newDocumentBuilder();
			return parser.parse(new InputSource(in));
		} catch (Exception e) {
			// ignore
		} finally {
			try {
				in.close();
			} catch (Exception e) {
				// ignore
			}
		}
		return null;
	}

	protected static void showHelp() {
		System.out.println("Usage: balloon.bat/sh [options]");
		System.out.println("   or: balloon.bat/sh contestURL user password [options]");
		System.out.println("   or: balloon.bat/sh contestPath [options]");
		System.out.println();
		System.out.println("  Options:");
		System.out.println("     --clean");
		System.out.println("         Removes all saved balloon data");
		System.out.println("     --help");
		System.out.println("         Shows this message");
		System.out.println("     --version");
		System.out.println("         Displays version information");
	}

	public static void main(String[] args) {
		Trace.init("ICPC Balloon Utility", "balloon", args);

		ContestSource contestSource = ArgumentParser.parse(args, new OptionParser() {
			@Override
			public boolean setOption(String option, List<Object> options) throws IllegalArgumentException {
				if ("--clean".equals(option)) {
					BalloonFileUtil.cleanAll();
					return true;
				}
				return false;
			}

			@Override
			public void showHelp() {
				BalloonUtility.showHelp();
			}
		});

		Display.setAppName("Balloon Utility");
		if (Taskbar.isTaskbarSupported() && Taskbar.getTaskbar().isSupported(Feature.ICON_IMAGE)) {
			try {
				BufferedImage image = ImageIO.read(BalloonUtility.class.getResourceAsStream("/images/balloonIcon.png"));
				Taskbar.getTaskbar().setIconImage(image);
			} catch (Exception e) {
				Trace.trace(Trace.INFO, "Couldn't set taskbar icon", e);
			}
		}

		Display display = new Display();
		final Shell shell = new Shell(display);
		shell.setText("Balloon Utility");
		Image image = new Image(display, BalloonUtility.class.getResourceAsStream("/images/balloonIcon.png"));
		shell.setImage(image);
		ErrorHandler.setShell(shell);

		if (contestSource == null) {
			try {
				ContestConnectionDialog cfd = new ContestConnectionDialog(shell);
				if (cfd.open() != 0) {
					display.dispose();
					image.dispose();
					return;
				}

				contestSource = cfd.getContestSource();
			} catch (Exception e) {
				ErrorHandler.error("Error connecting to contest", e);
			}
		}

		contestSource.outputValidation();
		if (contestSource instanceof RESTContestSource) {
			RESTContestSource restSource = (RESTContestSource) contestSource;
			if (ContestAPIHelper.isCDS())
				restSource.checkForUpdates("balloonUtil-");
		}

		BalloonUtility ui = new BalloonUtility();
		ui.contestSource = contestSource;

		Menu sysMenu = display.getSystemMenu();
		if (sysMenu != null) {
			for (MenuItem m : sysMenu.getItems()) {
				if (m.getID() == SWT.ID_ABOUT) {
					m.addSelectionListener(new SelectionAdapter() {
						@Override
						public void widgetSelected(SelectionEvent e) {
							showAbout(shell);
						}
					});
				}
			}
		}

		String printerName = getPreferences().get(PREF_PRINTER, null);
		if (printerName != null) {
			try {
				PrinterData[] printers = Printer.getPrinterList();
				if (printers != null) {
					for (PrinterData printer : printers) {
						if (printerName.equals(printer.name)) {
							printerData = printer;
							continue;
						}
					}
				}
			} catch (Exception e) {
				ErrorHandler.error("Could not reconnect to printer", e);
			}
		}

		ui.createUI(shell);
		ui.toString();

		shell.pack();
		shell.open();

		ui.connectToContest();

		while (!shell.isDisposed()) {
			if (!display.readAndDispatch())
				display.sleep();
		}
		display.dispose();
		image.dispose();
	}

	protected static Preferences getPreferences() {
		return balloonPrefs;
	}

	private void queueEncouragementRefresh() {
		if (encouragementButton.getSelection())
			queueTableRefresh();
	}

	private void queueTableRefresh() {
		if (tableRefreshPending)
			return;
		tableRefreshPending = true;
		runAsync(() -> {
			tableRefreshPending = false;
			refreshTable();
		});
	}

	protected void refreshTable() {
		Set<Balloon> selected = new HashSet<>();
		for (TableItem item : balloonTable.getSelection())
			selected.add((Balloon) item.getData());

		List<Balloon> visible = new ArrayList<>();
		Predicate<Balloon> encouragement = encouragementButton.getSelection()
				? BalloonContest.encouragementFilter(bc.getContest(), encouragementLimit.getSelection()) : balloon -> true;
		for (Balloon b : bc.getBalloons()) {
			if (isBalloonVisible(b) && encouragement.test(b))
				visible.add(b);
		}
		if (sortColumn >= 0)
			bc.sort(visible, sortColumn, sortIncreasing);

		List<TableItem> selection = new ArrayList<>();
		balloonTable.setRedraw(false);
		try {
			balloonTable.removeAll();
			for (Balloon b : visible) {
				TableItem item = new TableItem(balloonTable, SWT.NONE);
				updateTableItem(item, b);
				if (selected.contains(b))
					selection.add(item);
			}
			balloonTable.setSelection(selection.toArray(TableItem[]::new));
		} finally {
			balloonTable.setRedraw(true);
		}
		updateSelectionLabel();
	}

	private static void addLabelImageMenu(Shell shell, Menu printMenu, Path layoutFile) {
		Path customLogo = LabelLayout.logoOverride(layoutFile);
		MenuItem chooseImage = new MenuItem(printMenu, SWT.PUSH);
		chooseImage.setText("Choose Label &Image...");
		MenuItem resetImage = new MenuItem(printMenu, SWT.PUSH);
		resetImage.setText("Reset Label Image");
		printMenu.addListener(SWT.Show, event -> resetImage.setEnabled(Files.exists(customLogo)));

		chooseImage.addListener(SWT.Selection, event -> {
			FileDialog dialog = new FileDialog(shell, SWT.OPEN);
			dialog.setText("Choose Label Image");
			dialog.setFilterNames(new String[] { "Image files (PNG, JPEG)" });
			dialog.setFilterExtensions(new String[] { "*.png;*.jpg;*.jpeg" });
			String selected = dialog.open();
			if (selected == null)
				return;
			try {
				LabelLayout.saveCustomLogo(Path.of(selected), customLogo);
			} catch (IOException e) {
				ErrorHandler.error("Could not set the label image", e);
			}
		});

		resetImage.addListener(SWT.Selection, event -> {
			try {
				Files.deleteIfExists(customLogo);
			} catch (IOException e) {
				ErrorHandler.error("Could not reset the label image", e);
			}
		});
	}

	private void createMenu(final Shell shell) {
		Menu m = new Menu(shell, SWT.BAR);
		shell.setMenuBar(m);

		// print menu
		MenuItem printMenu = new MenuItem(m, SWT.CASCADE);
		printMenu.setText("&Print");
		Menu submenu = new Menu(shell, SWT.DROP_DOWN);
		printMenu.setMenu(submenu);

		MenuItem configurePrint = new MenuItem(submenu, SWT.PUSH);
		configurePrint.setText("&Configure Printer...");
		Path layoutFile = LabelLayout.configuredPath();
		if (layoutFile != null)
			addLabelImageMenu(shell, submenu, layoutFile);

		MenuItem separator = new MenuItem(submenu, SWT.SEPARATOR);
		separator.setData(null);

		final MenuItem printTest = new MenuItem(submenu, SWT.PUSH);
		printTest.setText("Print &Test Page");
		printTest.setEnabled(printerData != null);

		final MenuItem printSample = new MenuItem(submenu, SWT.PUSH);
		printSample.setText("Print &Sample Balloon");
		printSample.setEnabled(printerData != null);

		final MenuItem previewSample = new MenuItem(submenu, SWT.PUSH);
		previewSample.setText("Pre&view Sample Balloon");

		// reports menu
		MenuItem reportsMenu = new MenuItem(m, SWT.CASCADE);
		reportsMenu.setText("&Reports");
		submenu = new Menu(shell, SWT.DROP_DOWN);
		reportsMenu.setMenu(submenu);

		printSummary = new MenuItem(submenu, SWT.PUSH);
		printSummary.setText("Print &Selected Balloon Summary");
		printSummary.setEnabled(printerData != null);
		printSummary.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				TableItem[] tis = balloonTable.getSelection();
				if (tis == null || tis.length == 0)
					return;

				List<Balloon> list = new ArrayList<>();
				for (TableItem ti : tis)
					list.add((Balloon) ti.getData());

				Printer printer = new Printer(printerData);
				SummaryPrint sp = new SummaryPrint(printer);
				try {
					sp.print(bc, list);
				} catch (Exception e) {
					ErrorHandler.error("Error printing summary", e);
				}
				printer.dispose();
			}
		});

		final MenuItem printFullSummary = new MenuItem(submenu, SWT.PUSH);
		printFullSummary.setText("Print &Balloon Summary");
		printFullSummary.setEnabled(printerData != null);
		printFullSummary.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				List<Balloon> list = new ArrayList<>();
				for (TableItem ti : balloonTable.getItems())
					list.add((Balloon) ti.getData());

				Printer printer = new Printer(printerData);
				SummaryPrint sp = new SummaryPrint(printer);
				try {
					sp.print(bc, list);
				} catch (Exception e) {
					ErrorHandler.error("Error printing summary", e);
				}
				printer.dispose();
			}
		});

		final MenuItem printTeamSummary = new MenuItem(submenu, SWT.PUSH);
		printTeamSummary.setText("Print &Team Summary");
		printTeamSummary.setEnabled(printerData != null);
		printTeamSummary.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				Printer printer = new Printer(printerData);
				TeamSummaryPrint sp = new TeamSummaryPrint(printer);
				try {
					sp.print(bc.getContest());
				} catch (Exception e) {
					ErrorHandler.error("Error printing team summary", e);
				}
				printer.dispose();
			}
		});

		Preferences prefs = getPreferences();
		configurePrint.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				PrintDialog printDialog = new PrintDialog(shell);
				printerData = printDialog.open();
				if (printerData != null) {
					printTest.setEnabled(true);
					printFullSummary.setEnabled(true);
					printTeamSummary.setEnabled(true);
					printSample.setEnabled(true);

					try {
						prefs.put(PREF_PRINTER, printerData.name);
						prefs.sync();
					} catch (Exception e) {
						ErrorHandler.error("Error saving preferences", e);
					}
				}
			}
		});

		printTest.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				if (printerData == null)
					return;

				javax.swing.SwingUtilities.invokeLater(() -> {
					try {
						BalloonPrinter.printTest(printerData);
					} catch (Exception e) {
						ErrorHandler.error("Error printing test", e);
					}
				});
			}
		});

		printSample.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				if (printerData == null)
					return;

				javax.swing.SwingUtilities.invokeLater(() -> {
					try {
						balloonPrinter.print(printerData, null, null, messages);
					} catch (Exception e) {
						ErrorHandler.error("Error printing sample", e);
					}
				});
			}
		});

		previewSample.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				try {
					BalloonPrinter previewPrinter = new BalloonPrinter();
					previewPrinter.printPreview(shell, null, null, messages);
				} catch (Exception e) {
					ErrorHandler.error("Error printing sample", e);
				}
			}
		});

		// preferences menu
		MenuItem prefMenu = new MenuItem(m, SWT.CASCADE);
		prefMenu.setText("P&references");

		submenu = new Menu(shell, SWT.DROP_DOWN);
		prefMenu.setMenu(submenu);

		final MenuItem messagesMenu = new MenuItem(submenu, SWT.PUSH);
		messagesMenu.setText("&First Balloon Messages...");

		messagesMenu.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				try {
					FirstBalloonMessageDialog dialog = new FirstBalloonMessageDialog(shell, messages.clone());
					if (dialog.open() == 0) {
						messages = dialog.getMessages();
						try {
							prefs.put(PREF_MESSAGES, messages[0] + PREF_MESSAGES_SEPARATOR + messages[1]
									+ PREF_MESSAGES_SEPARATOR + messages[2] + PREF_MESSAGES_SEPARATOR + messages[3]);
							prefs.sync();
						} catch (Exception e) {
							ErrorHandler.error("Error saving balloon message preferences", e);
						}
					}
				} catch (Exception e) {
					ErrorHandler.error("Error opening balloon message preferences", e);
				}
			}
		});

		final MenuItem problemUUIDMenu = new MenuItem(submenu, SWT.CHECK);
		problemUUIDMenu.setText("Print balloons for problems with matching UUIDs");
		problemUUIDMenu.setSelection(prefs.getBoolean(PREF_PROBLEM_UUID, false));
		problemUUIDMenu.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent event) {
				try {
					boolean b = problemUUIDMenu.getSelection();
					prefs.putBoolean(PREF_PROBLEM_UUID, b);
					prefs.sync();
				} catch (Exception e) {
					ErrorHandler.error("Error saving preferences", e);
				}
			}
		});
	}

	protected static String getDateString() {
		return SDF.format(new Date());
	}

	protected void runAsync(final Runnable r) {
		if (balloonTable.isDisposed())
			return;

		balloonTable.getDisplay().asyncExec(() -> {
			if (balloonTable.isDisposed())
				return;

			r.run();
		});
	}

	protected long getTimeMs() {
		return (System.nanoTime() + nanoTimeDelta) / 1_000_000L;
	}

	/**
	 * Format contest time as a string.
	 *
	 * @param time contest time, in seconds
	 * @return
	 */
	protected String getContestTime(IContest contest) {
		if (contest == null)
			return "";

		Long clock = contest.getContestClock(getTimeMs());
		if (contest.getCountdownPauseTime() != null)
			return "Paused @ " + getTime(clock, true);

		IState state = contest.getState();
		if (state != null && state.getEnded() != null)
			return "Contest is over";

		return getTime(clock, true);
	}

	private static String getTime(double ms, boolean floor) {
		int ss = 0;
		if (floor)
			ss = (int) Math.floor(ms / 1000.0);
		else
			ss = (int) Math.ceil(ms / 1000.0);
		int h = (ss / 3600) % 48;
		int m = (Math.abs(ss) / 60) % 60;
		int s = (Math.abs(ss) % 60);

		StringBuilder sb = new StringBuilder();
		if (ms < 0 && h == 0)
			sb.append("-");
		sb.append(h + ":");
		if (m < 10)
			sb.append("0");
		sb.append(m + ":");
		if (s < 10)
			sb.append("0");
		sb.append(Math.abs(s));

		return sb.toString();
	}

	private static void showAbout(Shell shell) {
		MessageBox dialog = new MessageBox(shell, SWT.ICON_INFORMATION | SWT.OK);
		dialog.setText("About " + shell.getText());
		Package pack = BalloonUtility.class.getPackage();
		dialog.setMessage(shell.getText() + " version " + getVersion(pack.getSpecificationVersion()) + " (build "
				+ getVersion(pack.getImplementationVersion()) + ")");
		dialog.open();
	}

	private static String getVersion(String ver) {
		if (ver == null)
			return "dev";
		return ver;
	}
}
