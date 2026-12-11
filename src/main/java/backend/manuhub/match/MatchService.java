package backend.manuhub.match;

import backend.manuhub.exception.ErrorCode;
import backend.manuhub.exception.ManuHubException;
import backend.manuhub.exception.MatchNotFoundException;
import backend.manuhub.lineup.MatchLineupService;
import backend.manuhub.lineup.dto.MatchLineupResponse;
import backend.manuhub.match.dto.MatchInfo;
import backend.manuhub.match.dto.MatchListResponse;
import backend.manuhub.match.dto.MatchResponse;
import backend.manuhub.matchevent.MatchEventService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class MatchService {

    private static final int SEASON_START_MONTH = 6;
    private static final int SEASON_START_DAY = 1;
    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");
    private static final Set<String> LIVE_TARGET_STATUSES = Set.of(
            "NS", "1H", "HT", "2H", "ET", "BT", "P", "SUSP", "INT", "LIVE"
    );
    private static final long LIVE_WINDOW_HOURS = 3;

    private final Clock clock;

    private final MatchRepository matchRepository;
    private final MatchLineupService matchLineupService;
    private final MatchEventService matchEventService;

    @Transactional(readOnly = true)
    public MatchListResponse getMatches(Integer season) {
        List<Match> matches = season == null ? getAllMatches() : getSeasonMatches(season);

        return MatchListResponse.from(matches, LocalDateTime.now(KOREA_ZONE));
    }

    // 종료 경기의 누락 이벤트를 저장한 뒤 라인업을 조합하므로 조회 전체에 트랜잭션을 열지 않는다.
    public MatchResponse getMatch(Long matchId) {
        Match match = matchRepository.findById(matchId)
                .orElseThrow(() -> new ManuHubException(ErrorCode.NOT_FOUND_ERROR));
        // 종료·이벤트 누락 여부는 이벤트 조회 서비스에서 판단한다.
        matchEventService.getMatchEvents(matchId);
        // 단건 상세에서만 저장된 라인업을 함께 반환한다.
        MatchLineupResponse lineup = matchLineupService.getLineup(matchId);
        return MatchResponse.from(match, lineup);
    }

    /** 라이브 페이지에 보내는 경기 정보(라인업 제외)를 조회한다. 이벤트·라인업 조회 없이 Match만 읽는다. */
    public MatchInfo getMatchInfo(Long matchId) {
        Match match = matchRepository.findById(matchId)
                .orElseThrow(() -> new MatchNotFoundException(ErrorCode.MATCH_NOT_FOUND_ERROR));

        return MatchInfo.from(match);
    }

    /**
     * 라이브 페이지가 보여줄 경기 ID를 반환한다.
     * 진행 중인 경기가 있으면 그 경기, 없으면 가장 가까운 예정 경기, 둘 다 없으면 empty.
     */
    @Transactional(readOnly = true)
    public Optional<Long> findCurrentMatchId() {
        // NS/진행 중 상태이면서 킥오프가 3시간 전 이후인 경기 중 가장 이른 경기를 고른다.
        // 진행 중인 경기는 킥오프가 이미 지났으므로 예정 경기보다 앞서 정렬되어, 라이브가 있으면 라이브가 선택된다.
        // 진행 중인 경기가 없으면 자연스럽게 가장 가까운 예정 경기가 선택된다.
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), KOREA_ZONE);
        return matchRepository.findCurrentMatch(LIVE_TARGET_STATUSES, now.minusHours(LIVE_WINDOW_HOURS))
                .map(Match::getMatchId);
    }

    @Transactional(readOnly = true)
    public List<Match> findLiveMatches() {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), KOREA_ZONE);
        LocalDateTime kickoffFrom = now.minusHours(LIVE_WINDOW_HOURS);
        return matchRepository.findLiveTargets(LIVE_TARGET_STATUSES, kickoffFrom, now);
    }

    private List<Match> getAllMatches() {
        return matchRepository.findAllByOrderByDateAsc();
    }

    private List<Match> getSeasonMatches(Integer season) {
        LocalDateTime startDate = LocalDate.of(season, SEASON_START_MONTH, SEASON_START_DAY).atStartOfDay();
        LocalDateTime endDate = LocalDate.of(season + 1, SEASON_START_MONTH, SEASON_START_DAY).atStartOfDay();

        return matchRepository.findAllByDateGreaterThanEqualAndDateLessThanOrderByDateAsc(startDate, endDate);
    }
}
