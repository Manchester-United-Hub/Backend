package backend.manuhub.sse;

import backend.manuhub.lineup.MatchLineupService.LineupAvailable;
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
    private final MatchSnapshotService snapshotService;

    // 경기 이벤트 목록과 저장된 이벤트를 반영한 라인업을 보낸다.
    @EventListener
    public void handleLiveMatchEventsChanged(LiveMatchEventsChanged event) {
        Long matchId = event.events().matchId();
        log.info("[MatchSseEventListener] live events changed --> matchId={}", matchId);
        sseService.send(matchId, "match-events", event.events());
        sendLineup(matchId);
    }

    // 양 팀 라인업이 처음 저장되면 연결 중인 구독자에게 보낸다.
    @EventListener
    public void handleLineupAvailable(LineupAvailable event) {
        sendLineup(event.matchId());
    }

    // 경기 정보 이벤트 (스코어, 경기진행상태)
    @EventListener
    public void handleLiveMatchInfoChanged(LiveMatchInfoChanged event) {
        log.info("[MatchSseEventListener] live match info changed --> matchId={}", event.info().matchId());
        sseService.send(event.info().matchId(), "match-info", event.info());
    }

    // 라인업 전송 실패가 이미 성공한 저장 작업의 실패로 처리되지 않도록 한다.
    private void sendLineup(Long matchId) {
        try {
            sseService.send(matchId, "match-lineup", snapshotService.getMatchLineup(matchId));
        } catch (RuntimeException e) {
            log.warn("[MatchSseEventListener] lineup update failed. matchId={}", matchId, e);
        }
    }
}
