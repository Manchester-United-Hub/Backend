package backend.manuhub.match;

import backend.manuhub.common.util.SeasonProvider;
import backend.manuhub.match.dto.MatchInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MatchSchedulerTest {

    private static final LocalDateTime KICKOFF = LocalDateTime.of(2026, 8, 26, 20, 0);

    @Mock
    private MatchService matchService;

    @Mock
    private MatchInitializeService matchInitializeService;

    @Mock
    private SeasonProvider seasonProvider;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private MatchScheduler matchScheduler;

    @Test
    @DisplayName("6시간마다 현재 시즌 전체 경기 일정을 upsert한다")
    void upsertsCurrentSeasonMatches() {
        when(seasonProvider.getCurrentSeason()).thenReturn(2026);

        matchScheduler.upsertCurrentSeasonMatches();

        verify(matchInitializeService).saveMatches(39L, 2026, 33L);
    }

    @Test
    @DisplayName("라이브 경기가 있으면 갱신한 뒤 최신 경기 정보를 이벤트로 발행한다")
    void updatesLiveMatchAndPublishesInfo() {
        Match liveMatch = match(100L, "2H");
        when(matchService.findLiveMatches()).thenReturn(List.of(liveMatch));
        when(matchService.getMatchInfo(100L)).thenReturn(MatchInfo.from(liveMatch));

        matchScheduler.updateMatchesDuringMatchWindow();

        verify(matchInitializeService).updateMatch(100L);
        ArgumentCaptor<LiveMatchInfoChanged> captor = ArgumentCaptor.forClass(LiveMatchInfoChanged.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().info().matchId()).isEqualTo(100L);
    }

    @Test
    @DisplayName("라이브 경기가 없으면 외부 API 호출도 이벤트 발행도 하지 않는다")
    void skipsWhenNoLiveMatch() {
        when(matchService.findLiveMatches()).thenReturn(List.of());

        matchScheduler.updateMatchesDuringMatchWindow();

        verifyNoInteractions(matchInitializeService, eventPublisher);
    }

    @Test
    @DisplayName("갱신에 실패하면 이벤트를 발행하지 않고 예외도 밖으로 던지지 않는다")
    void doesNotPublishWhenUpdateFails() {
        Match liveMatch = match(100L, "2H");
        when(matchService.findLiveMatches()).thenReturn(List.of(liveMatch));
        doThrow(new RuntimeException("api error")).when(matchInitializeService).updateMatch(100L);

        assertDoesNotThrow(() -> matchScheduler.updateMatchesDuringMatchWindow());

        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    private Match match(Long matchId, String status) {
        return Match.create(
                matchId,
                KICKOFF,
                status,
                "Regular Season - 1",
                "Old Trafford",
                "Manchester",
                33L,
                "Manchester United",
                "home-logo",
                null,
                40L,
                "Liverpool",
                "away-logo",
                null,
                null,
                null,
                null,
                null
        );
    }
}
