package backend.manuhub.sse;

import backend.manuhub.lineup.MatchLineupService;
import backend.manuhub.lineup.dto.MatchLineupResponse;
import backend.manuhub.match.MatchService;
import backend.manuhub.match.dto.MatchInfo;
import backend.manuhub.matchevent.MatchEventService;
import backend.manuhub.matchevent.dto.MatchEventListGetResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MatchSnapshotService {

    private final MatchService matchService;
    private final MatchEventService matchEventService;
    private final MatchLineupService matchLineupService;

    public MatchInfo getMatchInfo(Long matchId) {
        return matchService.getMatchInfo(matchId);
    }

    public MatchEventListGetResponse getMatchEvents(Long matchId) {
        return matchEventService.getMatchEvents(matchId);
    }

    /** SSE로 보낼 현재 라인업과 선수별 경기 기록을 조회한다. */
    public MatchLineupResponse getMatchLineup(Long matchId) {
        return matchLineupService.getLineup(matchId);
    }
}
