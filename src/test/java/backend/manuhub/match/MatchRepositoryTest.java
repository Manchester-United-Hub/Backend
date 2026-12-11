package backend.manuhub.match;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class MatchRepositoryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 17, 12, 0);
    private static final Set<String> ACTIVE_STATUSES = Set.of(
            "1H", "HT", "2H", "ET", "BT", "P", "SUSP", "INT", "LIVE"
    );

    // MatchService.LIVE_TARGET_STATUSES와 같은 값 (NS + 진행 중 상태)
    private static final Set<String> LIVE_TARGET_STATUSES = Set.of(
            "NS", "1H", "HT", "2H", "ET", "BT", "P", "SUSP", "INT", "LIVE"
    );
    private static final LocalDateTime FROM = NOW.minusHours(3); // 킥오프 하한 (now - LIVE_WINDOW_HOURS)


    @Autowired
    private MatchRepository matchRepository;


    @Test
    @DisplayName("진행 중인 경기가 있으면 더 먼저 킥오프한 라이브 경기가 예정 경기보다 앞서 반환된다")
    void findCurrentMatch_livePreferredOverUpcoming() {
        matchRepository.saveAll(List.of(
                match(1L, NOW.minusHours(1), "2H"),
                match(2L, NOW.plusDays(2), "NS")
        ));

        Optional<Match> result = matchRepository.findCurrentMatch(LIVE_TARGET_STATUSES, FROM);

        assertThat(result).map(Match::getMatchId).contains(1L);
    }

    @Test
    @DisplayName("진행 중인 경기가 없으면 킥오프가 가장 가까운 예정 경기를 반환한다")
    void findCurrentMatch_nearestUpcoming() {
        matchRepository.saveAll(List.of(
                match(3L, NOW.plusDays(5), "NS"),
                match(4L, NOW.plusDays(2), "NS"),
                match(5L, NOW.minusDays(1), "FT")
        ));

        Optional<Match> result = matchRepository.findCurrentMatch(LIVE_TARGET_STATUSES, FROM);

        assertThat(result).map(Match::getMatchId).contains(4L);
    }

    @Test
    @DisplayName("킥오프 시각이 지났지만 아직 NS인 경기는 예정 경기보다 앞서 반환된다")
    void findCurrentMatch_kickoffPassedNotStarted() {
        matchRepository.saveAll(List.of(
                match(6L, NOW.minusMinutes(30), "NS"),
                match(7L, NOW.plusDays(2), "NS")
        ));

        Optional<Match> result = matchRepository.findCurrentMatch(LIVE_TARGET_STATUSES, FROM);

        assertThat(result).map(Match::getMatchId).contains(6L);
    }

    @Test
    @DisplayName("종료·연기·취소 상태의 경기는 제외한다")
    void findCurrentMatch_excludesNonTargetStatuses() {
        matchRepository.saveAll(List.of(
                match(8L, NOW.minusHours(1), "FT"),
                match(9L, NOW.plusDays(1), "PST"),
                match(10L, NOW.plusDays(2), "CANC")
        ));

        Optional<Match> result = matchRepository.findCurrentMatch(LIVE_TARGET_STATUSES, FROM);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("킥오프 하한보다 오래된 경기는 상태가 진행 중이어도 제외한다")
    void findCurrentMatch_excludesStaleMatches() {
        matchRepository.saveAll(List.of(
                match(11L, NOW.minusDays(1), "2H"), // 갱신이 멈춘 채 남은 경기
                match(12L, NOW.minusDays(1), "NS"),
                match(13L, NOW.plusDays(3), "NS")
        ));

        Optional<Match> result = matchRepository.findCurrentMatch(LIVE_TARGET_STATUSES, FROM);

        assertThat(result).map(Match::getMatchId).contains(13L);
    }

    @Test
    @DisplayName("조건에 맞는 경기가 없으면 빈 Optional을 반환한다")
    void findCurrentMatch_empty() {
        Optional<Match> result = matchRepository.findCurrentMatch(LIVE_TARGET_STATUSES, FROM);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("NS 경기는 하루 이내만 갱신하고 진행 중 경기는 시간 하한선을 적용하지 않는다")
    void findsMatchesInRequestedUpdateWindow() {
        matchRepository.saveAll(List.of(
                match(1L, NOW.minusHours(2), "NS"),
                match(2L, NOW.minusDays(2), "NS"),
                match(3L, NOW.minusDays(2), "2H"),
                match(4L, NOW.plusHours(1), "NS")
        ));

        List<Match> result = matchRepository.findAllToUpdateBeforeAndDuringMatch(
                "NS",
                NOW.minusDays(1),
                NOW.plusMinutes(10),
                ACTIVE_STATUSES
        );

        assertThat(result)
                .extracting(Match::getMatchId)
                .containsExactly(3L, 1L);
    }

    @Test
    @DisplayName("라인업 백필은 다음 재시도 시각이 지난 pending 경기만 조회한다")
    void findsOnlyRetryableLineupSyncTargets() {
        Match ready = match(10L, NOW.minusDays(2), "FT");
        Match waiting = match(11L, NOW.minusDays(1), "FT");
        waiting.recordLineupSyncFailure(NOW, 3);
        Match failed = match(12L, NOW.minusHours(12), "FT");
        failed.recordLineupSyncFailure(NOW, 3);
        failed.recordLineupSyncFailure(NOW, 3);
        failed.recordLineupSyncFailure(NOW, 3);
        matchRepository.saveAll(List.of(ready, waiting, failed));

        List<Match> result = matchRepository.findLineupSyncTargets(
                "pending",
                3,
                NOW,
                Set.of("FT", "AET", "PEN"),
                PageRequest.of(0, 5)
        );

        assertThat(result)
                .extracting(Match::getMatchId)
                .containsExactly(10L);
    }

    private Match match(Long matchId, LocalDateTime date, String status) {
        return Match.create(
                matchId,
                date,
                status,
                "Regular Season - 12",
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
