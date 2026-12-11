package backend.manuhub.sse;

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

    public MatchInfo getMatchInfo(Long matchId) {
        return matchService.getMatchInfo(matchId);
    }

    public MatchEventListGetResponse getMatchEvents(Long matchId) {
        return matchEventService.getMatchEvents(matchId);
    }
}
