package org.icpc.tools.balloon;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;
import org.icpc.tools.contest.model.internal.Contest;
import org.icpc.tools.contest.model.internal.ContestObject;
import org.icpc.tools.contest.model.internal.Group;
import org.icpc.tools.contest.model.internal.Info;
import org.icpc.tools.contest.model.internal.Judgement;
import org.icpc.tools.contest.model.internal.JudgementType;
import org.icpc.tools.contest.model.internal.Organization;
import org.icpc.tools.contest.model.internal.Problem;
import org.icpc.tools.contest.model.internal.State;
import org.icpc.tools.contest.model.internal.Submission;
import org.icpc.tools.contest.model.internal.Team;

public class BalloonTableTest {
    public static void main(String[] args) {
        Display display = new Display();
        Shell shell = new Shell(display);
        try {
            checkStartupConnectionWindow(shell);
            checkEncouragementFilter(shell);

            BalloonUtility ui = new BalloonUtility();
            ui.createUI(shell);
            Contest contest = new Contest();
            add(contest, new Group(), "room1", "name", "508");
            add(contest, new Group(), "room2", "name", "509");
            add(contest, new Group(), "room3", "name", "R510");
            add(contest, new Group(), "official", "name", "Participants");
            add(contest, new Group(), "starred", "name", "Out of Competition");
            add(contest, new Organization(), "university", "name", "SUSTech", "formal_name", "Southern University of Science and Technology");
            add(contest, new Team(), "team1", "name", "Alpha", "organization_id", "university",
                    "location", "{\"description\":\"R508-02\"}", "label", "900",
                    "group_ids", new Object[] { "official", "room2" });
            add(contest, new Team(), "team2", "name", "Beta", "location", "{\"description\":\"509-07\"}",
                    "group_ids", new Object[] { "starred", "room2", "unknown" });
            add(contest, new Team(), "team3", "name", "Gamma", "location", "{\"description\":\"R507-02\"}");
            add(contest, new Team(), "unseated", "name", "No Location", "label", "17", "group_ids", new Object[] { "room3" });
            add(contest, new Problem(), "z-id", "label", "A");
            add(contest, new Problem(), "a-id", "label", "B");
            ui.bc.setContest(contest);
            addBalloon(ui, contest, "3", "team2", "z-id");
            addBalloon(ui, contest, "2", "team1", "a-id");
            Balloon selected = addBalloon(ui, contest, "11", "team1", "z-id");
            ui.bc.add(new Balloon("missing-submission"));

            ui.filter = List.of("508");
            ui.refreshTable();
            expectRows(ui, "2", "11");
            LabelLayoutTest.check(ui.balloonTable.getItem(0).getText(BalloonContest.SORT_NAME).equals("Alpha")
                    && ui.balloonTable.getItem(0).getText(BalloonContest.SORT_SCHOOL).equals("Southern University of Science and Technology")
                    && ui.balloonTable.getItem(0).getText(BalloonContest.SORT_SEAT).equals("R508-02"),
                    "Show name, school and full seat separately, and give Location priority over group and label");
            LabelLayoutTest.check(BalloonContest.getContestRooms(contest).equals(List.of("507", "508", "509"))
                    && BalloonContest.getRoom(contest.getTeamById("unseated")) == null
                    && BalloonContest.getSeatLabel(contest.getTeamById("unseated")).isEmpty(),
                    "Only Location may supply a room or seat, even if category and label are set");
            LabelLayoutTest.check(BalloonUtility.parseRoomFilter("Participants|509").equals(List.of("509"))
                    && BalloonUtility.parseRoomFilter("R510").equals(List.of("510"))
                    && BalloonUtility.parseRoomFilter("Participants") == null, "Migrate old filter preferences");
            ui.balloonTable.setSelection(1);
            ui.balloonTable.notifyListeners(SWT.Selection, new Event());
            clickColumn(ui, BalloonContest.SORT_PROBLEM);
            expectRows(ui, "11", "2");
            LabelLayoutTest.check(ui.balloonTable.getSelection()[0].getData() == selected,
                    "Sorting must preserve selection by balloon identity");

            ui.filter = List.of("509");
            ui.balloonTable.removeAll();
            add(contest, new JudgementType(), "AC", "solved", true);
            Judgement replay = new Judgement();
            add(contest, replay, "j3", "submission_id", "3", "judgement_type_id", "AC",
                    "start_contest_time", "0:01:00.000", "end_contest_time", "0:01:01.000",
                    "start_time", "2026-12-07T00:01:00Z", "end_time", "2026-12-07T00:01:01Z");
            ui.updateOnJudgement(contest, replay);
            while (display.readAndDispatch()) {
                // Process the UI update scheduled by the event feed listener.
            }
            expectRows(ui, "3");
            LabelLayoutTest.check(ui.bc.getNumBalloons() == 4, "Replayed submissions must not create duplicate balloons");
            LabelLayoutTest.check(ui.balloonTable.getSelectionCount() == 0, "Filtering must clear hidden selections");
            ui.filter = List.of("508", "509");
            ui.refreshTable();
            expectRows(ui, "3", "11", "2");
            clickColumn(ui, BalloonContest.SORT_SUBMISSION_ID);
            expectRows(ui, "2", "3", "11");
            clickColumn(ui, BalloonContest.SORT_SUBMISSION_ID);
            expectRows(ui, "11", "3", "2");

            Balloon arriving = addBalloon(ui, contest, "7", "team1", "a-id");
            ui.createBalloon(arriving);
            expectRows(ui, "11", "7", "3", "2");
            clickColumn(ui, BalloonContest.SORT_PRINTED);
            selected.setPrinted(true);
            ui.updateBalloon(selected);
            expectRows(ui, "3", "2", "7", "11");

            ui.filter = List.of();
            ui.refreshTable();
            expectRows(ui);
            ui.filter = null;
            ui.refreshTable();
            expectRows(ui, "3", "2", "missing-submission", "7", "11");
            var earlier = LocalDateTime.of(2026, 12, 7, 23, 59, 59).atZone(ZoneId.systemDefault()).toInstant();
            selected.setPrintedAt(earlier);
            arriving.setPrintedAt(earlier.plusSeconds(2));
            clickColumn(ui, BalloonContest.SORT_PRINT_TIME);
            expectRows(ui, "11", "7", "3", "2", "missing-submission");
            LabelLayoutTest.check("2026-12-07 23:59:59".equals(ui.balloonTable.getItem(0)
                    .getText(BalloonContest.SORT_PRINT_TIME))
                    && ui.balloonTable.getItem(2).getText(BalloonContest.SORT_PRINT_TIME).isEmpty(),
                    "Show the local date and time, and leave unprinted rows blank");
            clickColumn(ui, BalloonContest.SORT_PRINT_TIME);
            expectRows(ui, "7", "11", "3", "2", "missing-submission");
            System.out.println("PASS: room filters, sort direction, retained selection, live insertions and printed updates");

            setChecked(ui.showPrintedButton, false);
            expectRows(ui, "3", "2", "missing-submission");
            ui.filter = List.of("508");
            ui.refreshTable();
            expectRows(ui, "2");
            setChecked(ui.showUnprintedButton, false);
            expectRows(ui);

            Balloon waiting = addBalloon(ui, contest, "21", "team1", "a-id");
            ui.createBalloon(waiting);
            expectRows(ui);

            setChecked(ui.showPrintedButton, true);
            expectRows(ui, "7", "11");
            waiting.setPrintedAt(earlier.plusSeconds(4));
            ui.updateBalloon(waiting);
            expectRows(ui, "21", "7", "11");
            selected.setPrinted(false);
            ui.updateBalloon(selected);
            expectRows(ui, "21", "7");
            setChecked(ui.showUnprintedButton, true);
            expectRows(ui, "21", "7", "2", "11");
            System.out.println("PASS: independent print filters, room composition and status changes");
        } finally {
            shell.dispose();
            display.dispose();
        }
    }

    private static void checkStartupConnectionWindow(Shell mainWindow) {
        Display display = mainWindow.getDisplay();
        display.asyncExec(() -> {
            Shell connection = Arrays.stream(display.getShells())
                    .filter(window -> window != mainWindow && window.isVisible())
                    .findFirst().orElseThrow();
            try {
                int required = SWT.ON_TOP | SWT.MIN | SWT.TITLE;
                LabelLayoutTest.check(connection.getParent() == null
                        && (connection.getStyle() & required) == required
                        && (connection.getStyle() & SWT.TOOL) == 0,
                        "The startup window must be a titled, minimizable top-level window that stays on top");
            } finally {
                connection.close();
            }
        });
        LabelLayoutTest.check(new ContestConnectionDialog(mainWindow).open() == 1,
                "Closing the startup window should cancel the connection");
        System.out.println("PASS: startup connection window is independent, minimizable and stays on top");
    }

    private static void checkEncouragementFilter(Shell parent) {
        Shell shell = new Shell(parent);
        try {
            BalloonUtility ui = new BalloonUtility();
            ui.createUI(shell);
            ui.filter = null;
            Contest contest = new Contest();
            add(contest, new Info(), "demo", "start_time", "2026-12-08T02:00:00Z",
                    "duration", "5:00:00.000", "scoreboard_freeze_duration", "1:00:00.000");
            add(contest, new State(), "state", "started", "2026-12-08T02:00:00Z", "frozen", "2026-12-08T04:00:00Z");
            add(contest, new JudgementType(), "AC", "solved", true);
            ui.bc.setContest(contest);

            addAccepted(contest, "101", "team1", "A", "1:50:00.000", "03:50");
            addAccepted(contest, "102", "team1", "B", "2:00:00.000", "04:00");
            addAccepted(contest, "103", "team1", "A", "1:59:00.000", "03:59");
            addAccepted(contest, "104", "team1", "C", "2:10:00.000", "04:10");
            addAccepted(contest, "105", "team2", "D", "2:01:00.000", "04:01");
            addAccepted(contest, "106", "team2", "E", "2:11:00.000", "04:11");
            for (String id : List.of("101", "102", "104", "105", "106"))
                ui.bc.add(new Balloon(id));
            ui.refreshTable();

            expectRows(ui, "101", "102", "104", "105", "106");
            setChecked(ui.encouragementButton, true);
            expectRows(ui, "101", "105");
            ui.encouragementLimit.setSelection(2);
            ui.encouragementLimit.notifyListeners(SWT.Modify, new Event());
            expectRows(ui, "101", "102", "105", "106");

            addAccepted(contest, "107", "team2", "F", "1:59:00.000", "03:59");
            Balloon judgedLate = new Balloon("107");
            ui.bc.add(judgedLate);
            ui.createBalloon(judgedLate);
            while (shell.getDisplay().readAndDispatch()) {
                // Apply the visibility refresh from the incoming result.
            }
            expectRows(ui, "101", "102", "105", "107");
            ui.encouragementLimit.setSelection(0);
            ui.encouragementLimit.notifyListeners(SWT.Modify, new Event());
            expectRows(ui, "101", "107");
            ui.bc.getBalloon("101").setPrinted(true);
            setChecked(ui.showPrintedButton, false);
            expectRows(ui, "107");
            setChecked(ui.encouragementButton, false);
            expectRows(ui, "102", "104", "105", "106", "107");
            System.out.println("PASS: encouragement quota, manual freeze boundary, duplicate ACs and late results");
        } finally {
            shell.dispose();
        }
    }

    private static void addAccepted(Contest contest, String id, String team, String problem, String relative, String time) {
        String absolute = "2026-12-08T" + time + ":00Z";
        add(contest, new Submission(), id, "team_id", team, "problem_id", problem, "contest_time", relative,
                "time", absolute);
        add(contest, new Judgement(), "j" + id, "submission_id", id, "judgement_type_id", "AC",
                "start_contest_time", relative, "start_time", absolute, "end_contest_time", relative, "end_time", absolute);
    }

    private static void add(Contest contest, ContestObject object, String id, Object... fields) {
        object.add("id", id);
        for (int i = 0; i < fields.length; i += 2)
            object.add((String) fields[i], fields[i + 1]);
        contest.add(object);
    }

    private static Balloon addBalloon(BalloonUtility ui, Contest contest, String id, String team, String problem) {
        add(contest, new Submission(), id, "team_id", team, "problem_id", problem, "contest_time", "0:01:00.000");
        Balloon balloon = new Balloon(id);
        balloon.setFlags(0);
        ui.bc.add(balloon);
        return balloon;
    }

    private static void clickColumn(BalloonUtility ui, int column) {
        ui.balloonTable.getColumn(column).notifyListeners(SWT.Selection, new Event());
    }

    private static void setChecked(Button button, boolean checked) {
        button.setSelection(checked);
        button.notifyListeners(SWT.Selection, new Event());
    }

    private static void expectRows(BalloonUtility ui, String... ids) {
        List<String> visible = Arrays.stream(ui.balloonTable.getItems())
                .map(row -> ((Balloon) row.getData()).getSubmissionId()).toList();
        LabelLayoutTest.check(visible.equals(List.of(ids)), "Expected " + List.of(ids) + ", got " + visible);
    }
}
