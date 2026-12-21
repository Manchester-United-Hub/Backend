package backend.manuhub.lineup;

import backend.manuhub.exception.ErrorCode;
import backend.manuhub.exception.ManuHubException;
import backend.manuhub.external.lineup.LineupApiResponse;
import backend.manuhub.external.lineup.LineupClient;
import backend.manuhub.lineup.dto.MatchLineupResponse;
import backend.manuhub.match.Match;
import backend.manuhub.match.MatchRepository;
import backend.manuhub.matchevent.MatchEvent;
import backend.manuhub.matchevent.MatchEventRepository;
import backend.manuhub.player.Player;
import backend.manuhub.player.PlayerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MatchLineupService {

    private static final String HOME = "home";
    private static final String AWAY = "away";
    private final MatchRepository matchRepository;
    private final LineupClient lineupClient;
    private final MatchLineupRepository matchLineupRepository;
    private final LineupPlayerRepository lineupPlayerRepository;
    private final MatchEventRepository matchEventRepository;
    private final PlayerRepository playerRepository;
    private final LineupReferenceSyncService lineupReferenceSyncService;
    private final LineupReferenceQueryService lineupReferenceQueryService;
    private final MatchLineupPersistenceService matchLineupPersistenceService;
    private final MatchLineupSyncStatusService matchLineupSyncStatusService;
    private final ApplicationEventPublisher eventPublisher;

    /** 일반 조회는 저장된 라인업만 반환하며 외부 API 호출, 참조 동기화, DB 저장을 수행하지 않는다. */
    public MatchLineupResponse getLineup(Long matchId) {
        Match match = matchRepository.findById(matchId)
                .orElseThrow(() -> new ManuHubException(ErrorCode.NOT_FOUND_ERROR));

        List<MatchLineup> savedLineups = matchLineupRepository.findAllByMatchId(matchId);
        if (!hasHomeAndAway(savedLineups)) {
            return new MatchLineupResponse(
                    matchId,
                    MatchLineupResponse.LineupStatus.NOT_AVAILABLE,
                    null,
                    null
            );
        }

        List<Long> lineupIds = savedLineups.stream()
                .map(MatchLineup::getId)
                .toList();
        List<LineupPlayer> savedPlayers =
                lineupPlayerRepository.findAllByLineupIdInOrderByLineupIdAscDisplayOrderAsc(lineupIds);
        LineupReferenceData references = lineupReferenceQueryService.load(savedLineups);
        Map<Long, Player> players = playerRepository.findAllById(savedPlayers.stream()
                        .map(LineupPlayer::getPlayerId)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Player::getPlayerId, Function.identity()));
        List<MatchEvent> events = matchEventRepository
                .findAllByMatch_MatchIdOrderByElapsedMinuteAscExtraMinuteAscIdAsc(matchId);

        // 저장된 전체 이벤트를 조합해 라이브 경기의 최신 선수 기록을 반환한다.
        return MatchLineupMapper.withPlayerRecords(
                MatchLineupMapper.toResponseFromEntities(match, savedLineups, savedPlayers, references),
                players,
                events
        );
    }

    /** 백필 성공 여부를 반환해 스케줄러가 실패 횟수와 다음 재시도 시각을 기록할 수 있게 한다. */
    public boolean backfillLineup(Long matchId) {
        Match match = matchRepository.findById(matchId)
                .orElseThrow(() -> new ManuHubException(ErrorCode.NOT_FOUND_ERROR));

        List<MatchLineup> savedLineups = matchLineupRepository.findAllByMatchId(matchId);
        if (hasHomeAndAway(savedLineups)) {
            matchLineupSyncStatusService.markCompleted(matchId);
            return true;
        }

        List<LineupApiResponse.Response> lineups = lineupClient.getLineups(matchId);
        LineupApiResponse.Response home = findTeamLineup(lineups, match.getHomeTeamId());
        LineupApiResponse.Response away = findTeamLineup(lineups, match.getAwayTeamId());

        if (home == null || away == null) {
            return false;
        }

        // 양 팀 라인업이 모두 공개된 경우에만 참조 정보와 이미지를 동기화한다.
        lineupReferenceSyncService.syncApiReferences(List.of(home, away));
        PersistedLineupData result = matchLineupPersistenceService.replaceLineups(matchId, home, away);
        if (result.newlySaved()) {
            // 저장이 끝난 뒤 연결된 구독자에게 첫 라인업을 알린다.
            eventPublisher.publishEvent(new LineupAvailable(matchId));
        }
        return true;
    }

    private boolean hasHomeAndAway(List<MatchLineup> lineups) {
        boolean hasHome = lineups.stream().anyMatch(lineup -> HOME.equals(lineup.getTeamType()));
        boolean hasAway = lineups.stream().anyMatch(lineup -> AWAY.equals(lineup.getTeamType()));
        return hasHome && hasAway;
    }

    private LineupApiResponse.Response findTeamLineup(
            List<LineupApiResponse.Response> lineups,
            Long teamId
    ) {
        return lineups.stream()
                .filter(lineup -> lineup.team() != null && teamId.equals(lineup.team().id()))
                .findFirst()
                .orElse(null);
    }

    public record LineupAvailable(Long matchId) {
    }
}
