package backend.manuhub.sse;

import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/matches")
@RequiredArgsConstructor
public class MatchSseController implements MatchSseAPI{

    private final MatchSseService matchSseService;

    // 현재 경기 SSE 연결. 현재 경기가 없으면 연결하지 않고 204로 응답한다.
    @GetMapping(value = "/live/events/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> connect() {
        return matchSseService.connect()
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
