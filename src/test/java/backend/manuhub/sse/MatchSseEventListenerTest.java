package backend.manuhub.sse;

import backend.manuhub.match.LiveMatchInfoChanged;
import backend.manuhub.match.dto.MatchInfo;
import backend.manuhub.matchevent.LiveMatchEventsChanged;
import backend.manuhub.matchevent.dto.MatchEventListGetResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
public class MatchSseEventListenerTest {


    @Mock
    private MatchSseService sseService;

    @InjectMocks
    private MatchSseEventListener listener;

    @Test
    @DisplayName("경기 이벤트가 바뀌면 match-events 이름으로 전체 목록을 전송한다")
    void sendsMatchEvents() {
        MatchEventListGetResponse events = new MatchEventListGetResponse(1L, List.of());

        listener.handleLiveMatchEventsChanged(new LiveMatchEventsChanged(events));

        verify(sseService).send(1L, "match-events", events);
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
