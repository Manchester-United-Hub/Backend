package backend.manuhub.sse;

import backend.manuhub.match.LiveMatchInfoChanged;
import backend.manuhub.matchevent.LiveMatchEventsChanged;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MatchSseEventListener {

    private final MatchSseService sseService;

    // 경기 중계 이벤트
    @EventListener
    public void handleLiveMatchEventsChanged(LiveMatchEventsChanged event) {
        log.info("[MatchSseEventListener] live events changed --> matchId={}", event.events().matchId());
        sseService.send(event.events().matchId(), "match-events", event.events());
    }

    // 경기 정보 이벤트 (스코어, 경기진행상태)
    @EventListener
    public void handleLiveMatchInfoChanged(LiveMatchInfoChanged event) {
        log.info("[MatchSseEventListener] live match info changed --> matchId={}", event.info().matchId());
        sseService.send(event.info().matchId(), "match-info", event.info());
    }


    // 라인업 이벤트

}
