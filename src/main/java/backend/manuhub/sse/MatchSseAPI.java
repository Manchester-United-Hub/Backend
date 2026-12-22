package backend.manuhub.sse;

import backend.manuhub.annotation.CommonErrorResponses;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Tag(name = "경기 실시간 중계 관련 API")
public interface MatchSseAPI {

    @Operation(
            summary = "현재 경기 SSE 연결",
            description = """
            라이브 페이지에 진입하면 이 엔드포인트로 SSE(Server-Sent Events) 연결을 맺습니다.
            브라우저의 `EventSource`로 연결하며, Swagger UI의 Try it out으로는 스트림을 확인할 수 없습니다.
            - 어떤 경기에 연결할지는 서버가 정합니다. 진행 중인 경기가 있으면 그 경기, 없으면 가장 가까운 예정 경기입니다.
            - 연결이 성공하면 `connect` 이벤트(data: connected)를 먼저 받습니다. 이때 `onopen`이 호출됩니다.
            - 진행 중인 경기도 예정 경기도 없으면 연결하지 않고 204를 응답합니다. `EventSource`는 `onerror`가 호출되고 연결이 종료(readyState=2)됩니다.
            - 연결은 2시간 후 서버가 닫으며, 브라우저가 자동으로 재연결합니다. 재연결 시점에는 현재 경기가 바뀌어 있을 수 있습니다.
            - 라이브 페이지를 벗어날 때는 `EventSource.close()`를 호출하세요.
    
            **전송 이벤트**
            연결 직후 아래 이벤트가 연결한 시점의 상태로 한 번씩 전송됩니다.
            각 이벤트의 data는 변경분이 아니라 해당 데이터의 전체 상태이므로, 받을 때마다 통째로 교체하면 됩니다.
            - `match-info`: 경기 정보(일정, 상태, 팀, 스코어, 진행 시간). 경기 중에는 1분마다 전송됩니다. 진행 시간(`elapsed`, `extra`)은 경기 전과 종료 후에는 null입니다.
            - `match-events`: 경기 중계 이벤트(골, 카드, 교체, VAR) 전체 목록. 이벤트가 바뀔 때만 전송됩니다.
            - `match-lineup`: 선수별 경기 기록이 반영된 라인업. 연결 직후, 양 팀 라인업이 처음 저장됐을 때, 경기 이벤트가 바뀔 때 전송됩니다. 양 팀 라인업이 없으면 `lineupStatus`는 `NOT_AVAILABLE`입니다.
            - 모든 data에 `matchId`가 들어 있습니다. 재연결로 현재 경기가 바뀌면 다른 경기의 데이터가 올 수 있으니 `matchId`로 구분하세요.
            - 재연결하면 연결 직후 데이터가 다시 전송됩니다.
            """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "연결 성공 (text/event-stream)",
                    content = @Content(
                            mediaType = "text/event-stream",
                            examples = @ExampleObject(value = """
                                    event: connect
                                    data: connected
                                    """)
                    )
            ),
            @ApiResponse(
                    responseCode = "204",
                    description = "진행 중인 경기도 예정 경기도 없어 연결하지 않음",
                    content = @Content
            )
    })
    @CommonErrorResponses
    ResponseEntity<SseEmitter> connect();
}
