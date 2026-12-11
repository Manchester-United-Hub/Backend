package backend.manuhub.match.dto;

import backend.manuhub.match.Match;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

public class MatchInfoTest {

    @Test
    @DisplayName("진행 중인 경기는 진행 시간과 추가 시간을 그대로 담는다")
    void keepsElapsedAndExtraWhileLive() {
        Match match = createMatch("2H", 90, 3);

        MatchInfo info = MatchInfo.from(match);

        assertEquals(90, info.elapsed());
        assertEquals(3, info.extra());
    }

    @Test
    @DisplayName("종료된 경기는 진행 시간과 추가 시간을 null로 반환한다")
    void clearsElapsedAndExtraWhenFinished() {
        for (String status : new String[]{"FT", "AET", "PEN"}) {
            MatchInfo info = MatchInfo.from(createMatch(status, 90, 5));

            assertNull(info.elapsed(), status);
            assertNull(info.extra(), status);
        }
    }

    @Test
    @DisplayName("경기 전에는 진행 시간이 null이다")
    void hasNoElapsedBeforeKickoff() {
        MatchInfo info = MatchInfo.from(createMatch("NS", null, null));

        assertNull(info.elapsed());
        assertNull(info.extra());
    }

    @Test
    @DisplayName("경기 고정 정보와 스코어를 함께 담는다")
    void containsMatchAndScore() {
        MatchInfo info = MatchInfo.from(createMatch("2H", 67, null));

        assertEquals(100L, info.matchId());
        assertEquals("2H", info.status());
        assertEquals("Manchester United", info.homeTeam().name());
        assertEquals("Liverpool", info.awayTeam().name());
        assertEquals(2, info.score().home());
        assertEquals(1, info.score().away());
    }

    private Match createMatch(String status, Integer elapsed, Integer extra) {
        return Match.create(
                100L,
                LocalDateTime.of(2026, 12, 1, 20, 0),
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
                2,
                1,
                elapsed,
                extra
        );
    }
}
