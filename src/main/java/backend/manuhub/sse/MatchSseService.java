package backend.manuhub.sse;

import backend.manuhub.match.MatchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Optional;
import java.util.function.Supplier;

@Slf4j
@Service
@RequiredArgsConstructor
public class MatchSseService {

    private static final long TIMEOUT_MS = 2 * 60 * 60 * 1000L;

    private final MatchSseRegistry matchSseRegistry;
    private final MatchService matchService;

    private final MatchSnapshotService snapshotService;

    /** 현재 경기(진행 중이거나 가장 가까운 예정 경기)에 SSE로 연결한다. 현재 경기가 없으면 empty (컨트롤러가 204로 응답). */
    public Optional<SseEmitter> connect() {
        Optional<Long> currentMatchId = matchService.findCurrentMatchId();
        if (currentMatchId.isEmpty()) {
            return Optional.empty();
        }
        Long matchId = currentMatchId.get();

        // 1. 연결 객체를 만들고, 끝날 때 정리되도록 콜백을 붙임
        SseEmitter emitter = createEmitter(matchId);

        // 2. 준비가 끝났으니 보관함에 등록
        matchSseRegistry.register(matchId, emitter);
        log.info("[MatchSseService] connected. matchId={}", matchId);

        // 3. 연결됐다는 첫 신호 전송
        sendConnectEvent(matchId, emitter);

        // 4. 연결한 시점의 경기 데이터를 이 연결에만 전송
        sendTo(matchId, emitter, "match-info", () -> snapshotService.getMatchInfo(matchId));
        sendTo(matchId, emitter, "match-events", () -> snapshotService.getMatchEvents(matchId));
        sendTo(matchId, emitter, "match-lineup", () -> snapshotService.getMatchLineup(matchId));

        return Optional.of(emitter);
    }

    /** 해당 경기에 연결된 모든 클라이언트에게 SSE 이벤트를 전송한다. 전송에 실패한 연결은 해제한다. */
    public void send(Long matchId, String eventName, Object data) {
        for (SseEmitter emitter : matchSseRegistry.getEmitters(matchId)) {
            try {
                emitter.send(SseEmitter.event().name(eventName).data(data));
            } catch (IOException | IllegalStateException e) {
                // 클라이언트가 이미 끊긴 연결이므로 보관함에서 뺀다.
                disconnect(matchId, emitter);
            }
        }
    }

    private SseEmitter createEmitter(Long matchId) {
        SseEmitter emitter = new SseEmitter(TIMEOUT_MS);

        // 연결이 어떤 이유로든 끝나면 레지스트리에서 뺀다.
        emitter.onCompletion(() -> disconnect(matchId, emitter)); // 정상 종료, 클라이언트 close/탭 닫기
        emitter.onTimeout(emitter::complete);                      // 타임아웃 → complete() → onCompletion으로 해제
        emitter.onError(e -> disconnect(matchId, emitter));        // 전송 실패 등

        return emitter;
    }

    private void disconnect(Long matchId, SseEmitter emitter) {
        // 같은 연결에 콜백이 여러 번 불려도 안전하다 (이미 없으면 아무 일도 안 한다).
        matchSseRegistry.unregister(matchId, emitter);
        log.info("[MatchSseService] disconnected. matchId={}", matchId);
    }

    private void sendConnectEvent(Long matchId, SseEmitter emitter) {
        try {
            emitter.send(SseEmitter.event().name("connect").data("connected"));
        } catch (IOException e) {
            disconnect(matchId, emitter);
        }
    }

    /** 데이터를 조회해 한 연결에만 전송한다. 조회가 실패해도 연결은 유지하고 나머지 이벤트는 계속 보낸다. */
    private void sendTo(Long matchId, SseEmitter emitter, String eventName, Supplier<Object> dataSupplier) {
        Object data;
        try {
            data = dataSupplier.get();
        } catch (Exception e) {
            log.warn("[MatchSseService] initial data failed. matchId={}, event={}", matchId, eventName, e);
            return;
        }
        sendEvent(matchId, emitter, eventName, data);
    }

    /** 한 연결에 이벤트 하나를 전송한다. 이미 끊긴 연결이면 보관함에서 뺀다. */
    private void sendEvent(Long matchId, SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
        } catch (IOException | IllegalStateException e) {
            // 클라이언트가 이미 끊겼거나 완료된 연결: 정상적인 경우라 disconnect 로그만 남긴다.
            disconnect(matchId, emitter);
        }
    }
}
