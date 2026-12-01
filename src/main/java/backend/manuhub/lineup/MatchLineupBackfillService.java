package backend.manuhub.lineup;

import backend.manuhub.match.Match;
import backend.manuhub.match.MatchRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class MatchLineupBackfillService {

    private static final String PENDING = "pending";
    private static final String NOT_STARTED = "NS";
    private static final int MAX_ATTEMPTS = 3;
    private static final Set<Long> PRE_MATCH_MINUTES = Set.of(45L, 30L, 15L);
    private static final Set<String> COMPLETED_MATCH_STATUSES = Set.of("FT", "AET", "PEN");
    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");

    private final MatchRepository matchRepository;
    private final MatchLineupService matchLineupService;
    private final MatchLineupSyncStatusService matchLineupSyncStatusService;
    private final Clock clock;

    public void syncOldest(int size) {
        // 실패한 작업을 매번 조회하지 않고, 재시도 가능 시각이 지난 pending 작업만 처리한다.
        List<Match> matches = matchRepository.findLineupSyncTargets(
                PENDING,
                MAX_ATTEMPTS,
                LocalDateTime.now(clock),
                COMPLETED_MATCH_STATUSES,
                PageRequest.of(0, size)
        );

        for (Match match : matches) {
            try {
                boolean completed = matchLineupService.backfillLineup(match.getMatchId());
                if (!completed) {
                    matchLineupSyncStatusService.recordFailure(match.getMatchId());
                }
            } catch (RuntimeException e) {
                matchLineupSyncStatusService.recordFailure(match.getMatchId());
                log.error(">>> MatchLineupBackfillService --> Lineup backfill failed. matchId={}",
                        match.getMatchId(), e);
            }
        }
    }

    public void syncPreMatchLineups() {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), KOREA_ZONE)
                .truncatedTo(ChronoUnit.MINUTES);
        List<Match> matches = matchRepository.findPreMatchLineupTargets(
                NOT_STARTED, now.plusMinutes(15), now.plusMinutes(46));

        for (Match match : matches) {
            if (!PRE_MATCH_MINUTES.contains(ChronoUnit.MINUTES.between(now, match.getDate()))) {
                continue;
            }
            try {
                // 경기 전 실패는 다음 예약 시점에 다시 확인하므로 실패 횟수에 포함하지 않는다.
                matchLineupService.backfillLineup(match.getMatchId());
            } catch (RuntimeException e) {
                log.warn(">>> MatchLineupBackfillService --> Pre-match lineup sync failed. matchId={}",
                        match.getMatchId(), e);
            }
        }
    }
}
