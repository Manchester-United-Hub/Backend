package backend.manuhub.match;

import backend.manuhub.common.util.SeasonProvider;
import backend.manuhub.match.dto.MatchInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class MatchScheduler {

    private static final Long PREMIER_LEAGUE_ID = 39L;
    private static final Long MANCHESTER_UNITED_TEAM_ID = 33L;

    private final MatchInitializeService matchInitializeService;
    private final MatchService matchService;
    private final SeasonProvider seasonProvider;
    private final ApplicationEventPublisher eventPublisher;

    @Scheduled(cron = "0 0 */6 * * *", zone = "Asia/Seoul")
    public void upsertCurrentSeasonMatches() {
        int currentSeason = seasonProvider.getCurrentSeason();

        log.info("[MatchScheduler] Current season match upsert started. season={}", currentSeason);
        matchInitializeService.saveMatches(PREMIER_LEAGUE_ID, currentSeason, MANCHESTER_UNITED_TEAM_ID);
        log.info("[MatchScheduler] Current season match upsert completed. season={}", currentSeason);
    }

    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void updateMatchesDuringMatchWindow() {
        /**
         * 진행중인 경기가 있는지 조회한다. (findLiveMatch)
         *
         * 없다면 바로 return --> 이럴 경우 평소에는 분당 1번씩만 DB 조회기 때문에 부담 x
         *
         * 진행중인 경기가 있다면
         * -> api 를 통해 해당 매치 정보를 받는다.
         * -> DB에 업데이트한다.
         *
         * 이벤트를 발행한다
         */
        List<Match> liveMatches = matchService.findLiveMatches();
        if (liveMatches.isEmpty()) return;

        Match match = liveMatches.getFirst();

        try {
            matchInitializeService.updateMatch(match.getMatchId());
            MatchInfo matchInfo = matchService.getMatchInfo(match.getMatchId());
            eventPublisher.publishEvent(new LiveMatchInfoChanged(matchInfo));
        } catch (Exception e) {
            log.error("[MatchScheduler] updateMatchesDuringMatchWindow failed. matchId={}", match.getMatchId(), e);
        }
    }
}
