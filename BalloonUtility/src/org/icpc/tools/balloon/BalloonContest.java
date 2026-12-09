package org.icpc.tools.balloon;

import java.math.BigInteger;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;
import java.util.regex.Pattern;

import org.icpc.tools.contest.model.IContest;
import org.icpc.tools.contest.model.IOrganization;
import org.icpc.tools.contest.model.IProblem;
import org.icpc.tools.contest.model.IState;
import org.icpc.tools.contest.model.ISubmission;
import org.icpc.tools.contest.model.ITeam;

public class BalloonContest {
	private static final Collator collator = Collator.getInstance(Locale.US);
	private static final Pattern NUMERIC_ID = Pattern.compile("[0-9]+");
	private static final Pattern ROOM_NAME = Pattern.compile("[Rr]?([0-9]+)");
	private static final Pattern SEAT_CODE = Pattern.compile("[Rr]?([0-9]+)-([0-9]+)");

	// these need to match the columns from BalloonUtility
	public static final int SORT_ID = 0;
	public static final int SORT_SUBMISSION_ID = 1;
	public static final int SORT_PROBLEM = 2;
	public static final int SORT_NAME = 3;
	public static final int SORT_SCHOOL = 4;
	public static final int SORT_SEAT = 5;
	public static final int SORT_TIME = 6;
	public static final int SORT_STATUS = 7;
	public static final int SORT_PRINTED = 8;
	public static final int SORT_PRINT_TIME = 9;

	public static final byte YES = 0;
	public static final byte NO = 1;
	public static final byte UNKNOWN = -1;

	private IContest contest;
	private List<Balloon> balloons = new ArrayList<>();

	public synchronized Balloon getBalloon(String submissionId) {
		if (submissionId == null)
			return null;

		for (Balloon b : balloons) {
			if (submissionId.equals(b.getSubmissionId()))
				return b;
		}
		return null;
	}

	public synchronized byte[] getFlags(Balloon b) {
		ISubmission submission = contest.getSubmissionById(b.getSubmissionId());
		if (submission == null)
			return new byte[] { NO, NO, NO, NO };

		String tId = submission.getTeamId();
		String pId = submission.getProblemId();
		ITeam team = contest.getTeamById(tId);
		if (team == null)
			return new byte[] { NO, NO, NO, NO };
		String room = getRoom(team);

		// first in contest, first in room, first for problem, first for team
		byte[] flags = new byte[] { YES, room == null ? NO : YES, YES, YES };

		ISubmission[] submissions = contest.getSubmissions();
		for (ISubmission s : submissions) {
			if (s.getContestTime() < submission.getContestTime()) {
				ITeam team2 = contest.getTeamById(s.getTeamId());
				if (team2 != null && contest.isTeamHidden(team2))
					continue;
				boolean sameRoom = room != null && room.equals(getRoom(team2));

				if (!contest.isJudged(s)) {
					if (flags[0] == YES)
						flags[0] = UNKNOWN;
					if (flags[1] == YES && sameRoom)
						flags[1] = UNKNOWN;
					if (flags[2] == YES && s.getProblemId().equals(pId))
						flags[2] = UNKNOWN;
					if (flags[3] == YES && s.getTeamId().equals(tId))
						flags[3] = UNKNOWN;
				}
				if (contest.isSolved(s)) {
					flags[0] = NO;
					if (sameRoom)
						flags[1] = NO;
					if (s.getProblemId().equals(pId))
						flags[2] = NO;
					if (s.getTeamId().equals(tId))
						flags[3] = NO;
				}
			}
		}
		return flags;
	}

	interface FlagListener {
		void updatedFlags(Balloon b);
	}

	public synchronized void updateFlags(FlagListener fl) {
		for (Balloon b : balloons) {
			if (b.getFlags() < 0) {
				if (updateFlags(b)) {
					fl.updatedFlags(b);
				}
			}
		}
	}

	private boolean updateFlags(Balloon b) {
		byte[] fl = getFlags(b);
		if (fl[0] == UNKNOWN || fl[1] == UNKNOWN || fl[2] == UNKNOWN || fl[3] == UNKNOWN)
			return false;
		int flags = 0;
		if (fl[0] == YES)
			flags = Balloon.FIRST_IN_CONTEST;
		if (fl[1] == YES)
			flags |= Balloon.FIRST_IN_GROUP;
		if (fl[2] == YES)
			flags |= Balloon.FIRST_FOR_PROBLEM;
		if (fl[3] == YES)
			flags |= Balloon.FIRST_FOR_TEAM;

		if (flags == b.getFlags())
			return false;

		b.setFlags(flags);
		return true;
	}

	public synchronized void add(Balloon b) {
		balloons.add(b);
	}

	public IContest getContest() {
		return contest;
	}

	public void setContest(IContest c) {
		contest = c;
	}

	public synchronized int getNumBalloons() {
		return balloons.size();
	}

	public synchronized Balloon[] getBalloons() {
		return balloons.toArray(new Balloon[0]);
	}

	public synchronized void save() {
		try {
			BalloonFileUtil.saveBalloons(contest, balloons);
		} catch (Exception e) {
			ErrorHandler.error("Error saving balloon list", e);
		}
	}

	public synchronized void load() {
		try {
			balloons = BalloonFileUtil.loadBalloons(contest);
		} catch (Exception e) {
			ErrorHandler.error("Error loading balloon list", e);
		}
	}

	record Seat(String room, String number) {
	}

	static Seat parseSeat(String text) {
		if (text == null)
			return null;
		var match = SEAT_CODE.matcher(text.strip());
		return match.matches() ? new Seat(match.group(1), match.group(2)) : null;
	}

	static String roomNumber(String name) {
		if (name == null)
			return null;
		var match = ROOM_NAME.matcher(name.strip());
		return match.matches() ? match.group(1) : null;
	}

	static List<String> getContestRooms(IContest contest) {
		return Arrays.stream(contest.getTeams()).map(BalloonContest::getRoom).filter(Objects::nonNull).distinct()
				.sorted(BalloonContest::compareIdentifiers).toList();
	}

	static String getRoom(ITeam team) {
		Seat seat = team == null ? null : parseSeat(team.getLocationDescription());
		return seat == null ? null : seat.room();
	}

	static String getSeatLabel(ITeam team) {
		String location = team.getLocationDescription();
		return location == null ? "" : location;
	}

	static String getSchoolName(IContest contest, ITeam team) {
		String organizationId = team.getOrganizationId();
		IOrganization school = organizationId == null ? null : contest.getOrganizationById(organizationId);
		return school == null ? "" : school.getActualFormalName();
	}

	private static int compareSeats(String first, String second) {
		Seat a = parseSeat(first);
		Seat b = parseSeat(second);
		if (a == null || b == null)
			return a == b ? compareIdentifiers(first, second) : a == null ? 1 : -1;
		int roomOrder = compareIdentifiers(a.room(), b.room());
		return roomOrder == 0 ? compareIdentifiers(a.number(), b.number()) : roomOrder;
	}

	static Predicate<Balloon> encouragementFilter(IContest contest, int limit) {
		if (contest == null)
			return balloon -> true;

		IState state = contest.getState();
		Long start = contest.getStartTime();
		if (start == null && state != null)
			start = state.getStarted();
		Long freeze = state == null ? null : state.getFrozen();
		Long freezeDuration = contest.getFreezeDuration();
		Long relativeFreeze = freezeDuration == null ? null : contest.getDuration() - freezeDuration;
		if (freeze == null || (start != null && freeze < start))
			freeze = start == null || relativeFreeze == null ? null : start + relativeFreeze;
		if (freeze == null && relativeFreeze == null)
			return balloon -> true;

		final Long contestStart = start;
		final boolean useWallClock = freeze != null;
		final long cutoff = useWallClock ? freeze : relativeFreeze;
		ToLongFunction<ISubmission> submissionTime = s -> {
			if (!useWallClock)
				return s.getContestTime();
			if (s.getTime() != Long.MIN_VALUE)
				return s.getTime();
			return contestStart == null || s.getContestTime() == Long.MIN_VALUE
					? Long.MIN_VALUE : contestStart + s.getContestTime();
		};

		// Count each team's first accepted submission per problem, regardless of printing or other filters.
		Map<String, Set<String>> solved = new HashMap<>();
		Map<String, Set<String>> eligible = new HashMap<>();
		Arrays.stream(contest.getSubmissions())
				.filter(s -> submissionTime.applyAsLong(s) != Long.MIN_VALUE && contest.isSolved(s))
				.sorted(Comparator.comparingLong(submissionTime)
						.thenComparing(ISubmission::getId, BalloonContest::compareIdentifiers))
				.forEach(s -> {
					Set<String> problems = solved.computeIfAbsent(s.getTeamId(), id -> new HashSet<>());
					if (problems.add(s.getProblemId())
							&& (submissionTime.applyAsLong(s) < cutoff || problems.size() <= limit))
						eligible.computeIfAbsent(s.getTeamId(), id -> new HashSet<>()).add(s.getProblemId());
				});

		return balloon -> {
			ISubmission s = contest.getSubmissionById(balloon.getSubmissionId());
			if (s == null)
				return false;
			long time = submissionTime.applyAsLong(s);
			return (time != Long.MIN_VALUE && time < cutoff)
					|| eligible.getOrDefault(s.getTeamId(), Set.of()).contains(s.getProblemId());
		};
	}

	public synchronized void sort(int column, boolean increasing) {
		sort(balloons, column, increasing);
	}

	synchronized void sort(List<Balloon> rows, int column, boolean increasing) {
		switch (column) {
			case SORT_ID -> sortBy(rows, Balloon::getId, Comparator.naturalOrder(), increasing);
			case SORT_SUBMISSION_ID -> sortBy(rows, Balloon::getSubmissionId, BalloonContest::compareIdentifiers, increasing);
			case SORT_PROBLEM -> sortBy(rows, b -> {
				ISubmission submission = getSubmission(b);
				IProblem problem = submission == null ? null : contest.getProblemById(submission.getProblemId());
				return problem == null ? null : problem.getLabel();
			}, BalloonContest::compareIdentifiers, increasing);
			case SORT_NAME -> sortBy(rows, b -> {
				ITeam team = getTeam(b);
				return team == null ? null : team.getActualDisplayName();
			}, collator::compare, increasing);
			case SORT_SCHOOL -> sortBy(rows, b -> {
				ITeam team = getTeam(b);
				return team == null ? null : getSchoolName(contest, team);
			}, collator::compare, increasing);
			case SORT_SEAT -> sortBy(rows, b -> {
				ITeam team = getTeam(b);
				return team == null ? null : getSeatLabel(team);
			}, BalloonContest::compareSeats, increasing);
			case SORT_TIME -> sortBy(rows, b -> {
				ISubmission submission = getSubmission(b);
				return submission == null ? null : submission.getContestTime();
			}, Comparator.<Long>naturalOrder(), increasing);
			case SORT_STATUS -> sortBy(rows, Balloon::getStatus, Comparator.naturalOrder(), increasing);
			case SORT_PRINTED -> sortBy(rows, Balloon::isPrinted, Comparator.naturalOrder(), increasing);
			case SORT_PRINT_TIME -> sortBy(rows, Balloon::getPrintedAt, Comparator.naturalOrder(), increasing);
		}
	}

	private ISubmission getSubmission(Balloon balloon) {
		return contest == null ? null : contest.getSubmissionById(balloon.getSubmissionId());
	}

	private ITeam getTeam(Balloon balloon) {
		ISubmission submission = getSubmission(balloon);
		return submission == null ? null : contest.getTeamById(submission.getTeamId());
	}

	private static int compareIdentifiers(String first, String second) {
		boolean firstNumeric = NUMERIC_ID.matcher(first).matches();
		boolean secondNumeric = NUMERIC_ID.matcher(second).matches();
		if (firstNumeric && secondNumeric)
			return new BigInteger(first).compareTo(new BigInteger(second));
		if (firstNumeric != secondNumeric)
			return firstNumeric ? -1 : 1;
		return first.compareTo(second);
	}

	private static <T> void sortBy(List<Balloon> rows, Function<Balloon, T> key,
			Comparator<? super T> order, boolean increasing) {
		Map<Balloon, T> values = new IdentityHashMap<>();
		for (Balloon balloon : rows)
			values.put(balloon, key.apply(balloon));
		Comparator<? super T> direction = increasing ? order : order.reversed();
		rows.sort(Comparator.comparing((Balloon b) -> values.get(b), Comparator.nullsLast(direction))
				.thenComparingInt(Balloon::getId));
	}
}
