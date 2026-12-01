package backend.manuhub.lineup;

import backend.manuhub.coach.Coach;
import backend.manuhub.lineup.dto.MatchLineupResponse;
import backend.manuhub.match.Match;
import backend.manuhub.matchevent.MatchEvent;
import backend.manuhub.player.Player;
import backend.manuhub.team.Team;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public class MatchLineupMapper {

    private static final String HOME = "home";
    private static final String AWAY = "away";
    private static final String STARTER = "starter";
    private static final String SUBSTITUTE = "substitute";

    private MatchLineupMapper() {
    }

    // 저장된 라인업과 선수를 홈·원정 및 선발·후보로 나눠 기본 응답을 만든다.
    public static MatchLineupResponse toResponseFromEntities(
            Match match,
            List<MatchLineup> lineups,
            List<LineupPlayer> players,
            LineupReferenceData references
    ) {
        Map<String, MatchLineup> lineupByTeamType = lineups.stream()
                .collect(Collectors.toMap(MatchLineup::getTeamType, Function.identity(), (first, ignored) -> first));

        MatchLineup homeLineup = lineupByTeamType.get(HOME);
        MatchLineup awayLineup = lineupByTeamType.get(AWAY);
        if (homeLineup == null || awayLineup == null) {
            return new MatchLineupResponse(
                    match.getMatchId(),
                    MatchLineupResponse.LineupStatus.NOT_AVAILABLE,
                    null,
                    null
            );
        }

        Map<Long, List<LineupPlayer>> playersByLineupId = players.stream()
                .collect(Collectors.groupingBy(LineupPlayer::getLineupId));

        MatchLineupResponse.TeamLineupResponse home = toTeamLineupResponse(
                homeLineup,
                playersByLineupId.getOrDefault(homeLineup.getId(), List.of()),
                references
        );
        MatchLineupResponse.TeamLineupResponse away = toTeamLineupResponse(
                awayLineup,
                playersByLineupId.getOrDefault(awayLineup.getId(), List.of()),
                references
        );

        return new MatchLineupResponse(
                match.getMatchId(),
                MatchLineupResponse.LineupStatus.AVAILABLE,
                home,
                away
        );
    }

    // 기본 라인업의 배치를 유지하면서 선수 사진과 경기 기록을 추가한다.
    public static MatchLineupResponse withPlayerRecords(
            MatchLineupResponse lineup,
            Map<Long, Player> players,
            List<MatchEvent> events
    ) {
        if (lineup.lineupStatus() != MatchLineupResponse.LineupStatus.AVAILABLE) {
            return lineup;
        }

        Map<Long, PlayerRecords> records = new HashMap<>();
        events.forEach(event -> addEvent(records, event));
        return new MatchLineupResponse(
                lineup.matchId(),
                lineup.lineupStatus(),
                withPlayerRecords(lineup.home(), players, records),
                withPlayerRecords(lineup.away(), players, records)
        );
    }

    // 골·도움·카드·교체 이벤트를 해당 선수의 임시 기록에 분류한다.
    private static void addEvent(Map<Long, PlayerRecords> records, MatchEvent event) {
        if (event.getType() == null) {
            return;
        }

        switch (event.getType()) {
            case GOAL -> {
                MatchLineupResponse.GoalType goalType = goalType(event.getDetail());
                if (goalType != null && event.getPlayerId() != null) {
                    records(records, event.getPlayerId()).goals.add(new MatchLineupResponse.GoalResponse(
                            event.getElapsedMinute(), event.getExtraMinute(), goalType));
                }
                if (goalType != null && goalType != MatchLineupResponse.GoalType.OWN_GOAL
                        && event.getAssistPlayerId() != null) {
                    records(records, event.getAssistPlayerId()).assists.add(new MatchLineupResponse.AssistResponse(
                            event.getElapsedMinute(), event.getExtraMinute(),
                            event.getPlayerId(), event.getPlayerName()));
                }
            }
            case CARD -> {
                MatchLineupResponse.CardType cardType = cardType(event.getDetail());
                if (cardType != null && event.getPlayerId() != null) {
                    records(records, event.getPlayerId()).cards.add(new MatchLineupResponse.CardResponse(
                            event.getElapsedMinute(), event.getExtraMinute(), cardType));
                }
            }
            case SUBSTITUTION -> {
                addSubstitution(records, event, event.getPlayerId(),
                        MatchLineupResponse.SubstitutionDirection.OUT,
                        event.getAssistPlayerId(), event.getAssistPlayerName());
                addSubstitution(records, event, event.getAssistPlayerId(),
                        MatchLineupResponse.SubstitutionDirection.IN,
                        event.getPlayerId(), event.getPlayerName());
            }
            case VAR -> { }
        }
    }

    // 교체된 선수에게 IN 또는 OUT 기록과 상대 선수 정보를 추가한다.
    private static void addSubstitution(
            Map<Long, PlayerRecords> records,
            MatchEvent event,
            Long playerId,
            MatchLineupResponse.SubstitutionDirection direction,
            Long counterpartId,
            String counterpartName
    ) {
        if (playerId != null) {
            records(records, playerId).substitutions.add(new MatchLineupResponse.SubstitutionResponse(
                    direction, event.getElapsedMinute(), event.getExtraMinute(), counterpartId, counterpartName));
        }
    }

    // 팀 정보는 유지하고 선발·후보 선수 목록에 기록을 붙인다.
    private static MatchLineupResponse.TeamLineupResponse withPlayerRecords(
            MatchLineupResponse.TeamLineupResponse team,
            Map<Long, Player> players,
            Map<Long, PlayerRecords> records
    ) {
        return new MatchLineupResponse.TeamLineupResponse(
                team.teamId(), team.name(), team.logo(), team.formation(), team.coach(),
                withPlayerRecords(team.startPlayers(), players, records),
                withPlayerRecords(team.substitutes(), players, records)
        );
    }

    // 선수별 사진과 수집된 기록을 포함한 새 응답 목록을 만든다.
    private static List<MatchLineupResponse.PlayerResponse> withPlayerRecords(
            List<MatchLineupResponse.PlayerResponse> lineupPlayers,
            Map<Long, Player> players,
            Map<Long, PlayerRecords> records
    ) {
        return lineupPlayers.stream().map(lineupPlayer -> {
            Player player = players.get(lineupPlayer.playerId());
            PlayerRecords playerRecords = records.getOrDefault(lineupPlayer.playerId(), new PlayerRecords());
            return new MatchLineupResponse.PlayerResponse(
                    lineupPlayer.playerId(), lineupPlayer.name(), lineupPlayer.number(),
                    lineupPlayer.position(), lineupPlayer.grid(), player == null ? null : player.getPhoto(),
                    List.copyOf(playerRecords.goals), List.copyOf(playerRecords.assists),
                    List.copyOf(playerRecords.cards), List.copyOf(playerRecords.substitutions)
            );
        }).toList();
    }

    // 선수의 임시 기록을 가져오고 없으면 빈 기록을 생성한다.
    private static PlayerRecords records(Map<Long, PlayerRecords> records, Long playerId) {
        return records.computeIfAbsent(playerId, ignored -> new PlayerRecords());
    }

    // 외부 API의 골 상세 문자열을 응답용 골 종류로 변환한다.
    private static MatchLineupResponse.GoalType goalType(String detail) {
        if (detail == null) {
            return null;
        }
        return switch (detail) {
            case "Normal Goal" -> MatchLineupResponse.GoalType.NORMAL;
            case "Penalty" -> MatchLineupResponse.GoalType.PENALTY;
            case "Own Goal" -> MatchLineupResponse.GoalType.OWN_GOAL;
            default -> null;
        };
    }

    // 외부 API의 카드 상세 문자열을 응답용 카드 종류로 변환한다.
    private static MatchLineupResponse.CardType cardType(String detail) {
        if (detail == null) {
            return null;
        }
        return switch (detail) {
            case "Yellow Card" -> MatchLineupResponse.CardType.YELLOW;
            case "Red Card", "Red card" -> MatchLineupResponse.CardType.RED;
            case "Second Yellow card", "Second Yellow Card", "Yellow-Red Card" ->
                    MatchLineupResponse.CardType.SECOND_YELLOW;
            default -> null;
        };
    }

    private static class PlayerRecords {
        private final List<MatchLineupResponse.GoalResponse> goals = new ArrayList<>();
        private final List<MatchLineupResponse.AssistResponse> assists = new ArrayList<>();
        private final List<MatchLineupResponse.CardResponse> cards = new ArrayList<>();
        private final List<MatchLineupResponse.SubstitutionResponse> substitutions = new ArrayList<>();
    }

    // 저장된 팀 라인업과 선발·후보 선수를 기본 응답으로 변환한다.
    private static MatchLineupResponse.TeamLineupResponse toTeamLineupResponse(
            MatchLineup lineup,
            List<LineupPlayer> players,
            LineupReferenceData references
    ) {
        Team team = references.teams().get(lineup.getTeamId());
        return new MatchLineupResponse.TeamLineupResponse(
                lineup.getTeamId(),
                team == null ? null : team.getName(),
                team == null ? null : team.getLogoUrl(),
                lineup.getFormation(),
                toCoachResponse(lineup.getCoachId(), references),
                toPlayerResponses(players, STARTER),
                toPlayerResponses(players, SUBSTITUTE)
        );
    }

    // 저장된 감독 ID로 이름과 사진을 조회 결과에서 찾아 응답으로 만든다.
    private static MatchLineupResponse.CoachResponse toCoachResponse(
            Long coachId,
            LineupReferenceData references
    ) {
        if (coachId == null) {
            return null;
        }

        Coach coach = references.coaches().get(coachId);
        if (coach == null) {
            return null;
        }

        return new MatchLineupResponse.CoachResponse(
                coach.getId(),
                coach.getName(),
                coach.getPhoto()
        );
    }

    // 저장된 선수 중 선발 또는 후보만 골라 기본 선수 응답으로 변환한다.
    private static List<MatchLineupResponse.PlayerResponse> toPlayerResponses(
            List<LineupPlayer> players,
            String playerType
    ) {
        return players.stream()
                .filter(player -> playerType.equals(player.getPlayerType()))
                .map(player -> new MatchLineupResponse.PlayerResponse(
                        player.getPlayerId(),
                        player.getPlayerName(),
                        player.getNumber(),
                        player.getPosition(),
                        player.getGrid()
                ))
                .toList();
    }
}
