package backend.manuhub.sse;

import backend.manuhub.lineup.MatchLineupService.LineupAvailable;
import backend.manuhub.lineup.dto.MatchLineupResponse;
import backend.manuhub.match.LiveMatchInfoChanged;
import backend.manuhub.match.dto.MatchInfo;
import backend.manuhub.matchevent.LiveMatchEventsChanged;
import backend.manuhub.matchevent.dto.MatchEventListGetResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
public class MatchSseEventListenerTest {


    @Mock
    private MatchSseService sseService;

    @Mock
    private MatchSnapshotService snapshotService;

    @InjectMocks
    private MatchSseEventListener listener;

    @Test
    @DisplayName("경기 이벤트가 바뀌면 이벤트 목록과 최신 라인업을 차례로 전송한다")
    void sendsMatchEventsAndLineup() {
        MatchEventListGetResponse events = new MatchEventListGetResponse(1L, List.of());
        MatchLineupResponse lineup = new MatchLineupResponse(
                1L, MatchLineupResponse.LineupStatus.NOT_AVAILABLE, null, null);
        given(snapshotService.getMatchLineup(1L)).willReturn(lineup);

        listener.handleLiveMatchEventsChanged(new LiveMatchEventsChanged(events));

        InOrder updates = inOrder(sseService);
        updates.verify(sseService).send(1L, "match-events", events);
        updates.verify(sseService).send(1L, "match-lineup", lineup);
    }

    @Test
    @DisplayName("라인업이 처음 저장되면 라인업 이벤트만 전송한다")
    void sendsLineupOnFirstAvailability() {
        MatchLineupResponse lineup = mock(MatchLineupResponse.class);
        given(snapshotService.getMatchLineup(1L)).willReturn(lineup);

        listener.handleLineupAvailable(new LineupAvailable(1L));

        verify(sseService).send(1L, "match-lineup", lineup);
        verifyNoMoreInteractions(sseService);
    }

    @Test
    @DisplayName("경기 정보가 바뀌면 match-info 이름으로 경기 정보를 전송한다")
    void sendsMatchInfo() {
        MatchInfo info = mock(MatchInfo.class);
        given(info.matchId()).willReturn(1L);

        listener.handleLiveMatchInfoChanged(new LiveMatchInfoChanged(info));

        verify(sseService).send(1L, "match-info", info);
    }
}
