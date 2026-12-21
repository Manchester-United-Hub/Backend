package backend.manuhub.sse;

import backend.manuhub.match.MatchService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class MatchSseServiceTest {

    @InjectMocks
    private MatchSseService matchSseService;

    @Mock
    private MatchSseRegistry matchSseRegistry;

    @Mock
    private MatchService matchService;

    @Mock
    private MatchSnapshotService snapshotService;

    @Test
    @DisplayName("현재 경기가 없으면 빈 Optional을 반환하고 등록하지 않는다")
    void connect_noCurrentMatch() {
        given(matchService.findCurrentMatchId()).willReturn(Optional.empty());

        Optional<SseEmitter> result = matchSseService.connect();

        assertThat(result).isEmpty();
        verifyNoInteractions(matchSseRegistry, snapshotService);
    }

    @Test
    @DisplayName("현재 경기가 있으면 emitter를 반환하고 등록한 뒤 해당 시점 데이터를 조회한다")
    void connect_success() {
        given(matchService.findCurrentMatchId()).willReturn(Optional.of(1L));

        Optional<SseEmitter> result = matchSseService.connect();

        assertThat(result).isPresent();
        verify(matchSseRegistry).register(eq(1L), eq(result.get()));
        InOrder initialData = inOrder(snapshotService);
        initialData.verify(snapshotService).getMatchInfo(1L);
        initialData.verify(snapshotService).getMatchEvents(1L);
        initialData.verify(snapshotService).getMatchLineup(1L);
    }

    @Test
    @DisplayName("초기 데이터 조회가 실패해도 연결은 유지하고 다음 데이터는 계속 보낸다")
    void connect_snapshotFailure_keepsConnection() {
        given(matchService.findCurrentMatchId()).willReturn(Optional.of(1L));
        given(snapshotService.getMatchInfo(1L)).willThrow(new RuntimeException("db error"));

        Optional<SseEmitter> result = matchSseService.connect();

        assertThat(result).isPresent();
        verify(matchSseRegistry, never()).unregister(any(), any());
        verify(snapshotService).getMatchEvents(1L);
    }

    @Test
    @DisplayName("send는 해당 경기에 연결된 모든 emitter에 이벤트를 전송한다")
    void send_toAllEmitters() throws IOException {
        SseEmitter first = mock(SseEmitter.class);
        SseEmitter second = mock(SseEmitter.class);
        given(matchSseRegistry.getEmitters(1L)).willReturn(List.of(first, second));

        matchSseService.send(1L, "match-info", "data");

        verify(first).send(any(SseEmitter.SseEventBuilder.class));
        verify(second).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    @DisplayName("send 중 전송에 실패한 emitter는 등록에서 제거한다")
    void send_failure_unregistersEmitter() throws IOException {
        SseEmitter broken = mock(SseEmitter.class);
        given(matchSseRegistry.getEmitters(1L)).willReturn(List.of(broken));
        doThrow(new IOException("broken pipe")).when(broken).send(any(SseEmitter.SseEventBuilder.class));

        matchSseService.send(1L, "match-info", "data");

        verify(matchSseRegistry).unregister(1L, broken);
    }
}
