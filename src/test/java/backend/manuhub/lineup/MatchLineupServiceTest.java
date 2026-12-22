package backend.manuhub.lineup;

import backend.manuhub.coach.Coach;
import backend.manuhub.external.lineup.LineupApiResponse;
import backend.manuhub.external.lineup.LineupClient;
import backend.manuhub.lineup.dto.MatchLineupResponse;
import backend.manuhub.match.Match;
import backend.manuhub.match.MatchRepository;
import backend.manuhub.matchevent.MatchEvent;
import backend.manuhub.matchevent.MatchEventRepository;
import backend.manuhub.matchevent.MatchEventType;
import backend.manuhub.player.Player;
import backend.manuhub.player.PlayerRepository;
import backend.manuhub.team.Team;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@SpringBootTest
@ActiveProfiles("test")
@RecordApplicationEvents
@DisplayName("MatchLineupService 테스트")
class MatchLineupServiceTest {

    private static final Long MATCH_ID = 12345L;

    @Autowired
    private MatchLineupService matchLineupService;

    @Autowired
    private ApplicationEvents applicationEvents;

    @Autowired
    private MatchRepository matchRepository;

    @Autowired
    private MatchLineupRepository matchLineupRepository;

    @Autowired
    private LineupPlayerRepository lineupPlayerRepository;

    @MockitoBean
    private LineupClient lineupClient;

    @MockitoBean
    private LineupReferenceSyncService lineupReferenceSyncService;

    @MockitoBean
    private LineupReferenceQueryService lineupReferenceQueryService;

    @MockitoBean
    private MatchEventRepository matchEventRepository;

    @MockitoBean
    private PlayerRepository playerRepository;

    @AfterEach
    void clear() {
        lineupPlayerRepository.deleteAll();
        matchLineupRepository.deleteAll();
        matchRepository.deleteAll();
    }

    @Test
    @DisplayName("저장된 라인업을 외부 동기화 없이 조회한다")
    void readsSavedLineupWithoutExternalSynchronization() {
        matchRepository.save(createMatch());
        List<MatchLineup> lineups = saveLineups();
        saveLineupPlayers(lineups);
        given(lineupReferenceQueryService.load(anyList())).willReturn(createReferences());

        MatchLineupResponse response = matchLineupService.getLineup(MATCH_ID);

        assertAvailableLineup(response);
        assertThat(matchLineupRepository.findAllByMatchId(MATCH_ID))
                .hasSize(2)
                .extracting(MatchLineup::getTeamType)
                .containsExactlyInAnyOrder("home", "away");
        assertThat(lineupPlayerRepository.findAll()).hasSize(4);
        then(lineupClient).should(never()).getLineups(MATCH_ID);
        then(lineupReferenceSyncService).shouldHaveNoInteractions();
        then(lineupReferenceQueryService).should().load(anyList());
    }

    @Test
    @DisplayName("저장된 라인업이 없으면 외부 API를 호출하지 않고 미제공 상태를 반환한다")
    void returnsNotAvailableWithoutExternalCall() {
        matchRepository.save(createMatch());

        MatchLineupResponse response = matchLineupService.getLineup(MATCH_ID);

        assertThat(response.lineupStatus()).isEqualTo(MatchLineupResponse.LineupStatus.NOT_AVAILABLE);
        assertThat(response.home()).isNull();
        assertThat(response.away()).isNull();
        then(lineupClient).shouldHaveNoInteractions();
        then(lineupReferenceSyncService).shouldHaveNoInteractions();
        then(lineupReferenceQueryService).shouldHaveNoInteractions();
        then(matchEventRepository).shouldHaveNoInteractions();
        then(playerRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("라인업 선수에게 사진과 골·도움·카드·교체 기록을 포함한다")
    void includesPlayerRecords() {
        Match match = matchRepository.save(createMatch());
        List<MatchLineup> lineups = saveLineups();
        saveLineupPlayers(lineups);
        given(lineupReferenceQueryService.load(anyList())).willReturn(createReferences());
        given(playerRepository.findAllById(any())).willReturn(List.of(
                Player.create(1L, "Home Starter", null, null, null, null, "player-photo")
        ));
        given(matchEventRepository.findAllByMatch_MatchIdOrderByElapsedMinuteAscExtraMinuteAscIdAsc(MATCH_ID))
                .willReturn(List.of(
                        MatchEvent.create(match, 34, null, 33L, "Manchester United",
                                1L, "Home Starter", 2L, "Home Substitute",
                                MatchEventType.GOAL, "Normal Goal", null),
                        MatchEvent.create(match, 50, null, 33L, "Manchester United",
                                1L, "Home Starter", null, null,
                                MatchEventType.CARD, "Yellow Card", null),
                        MatchEvent.create(match, 60, null, 33L, "Manchester United",
                                1L, "Home Starter", 2L, "Home Substitute",
                                MatchEventType.SUBSTITUTION, "Substitution", null)
                ));

        MatchLineupResponse response = matchLineupService.getLineup(MATCH_ID);

        MatchLineupResponse.PlayerResponse starter = response.home().startPlayers().getFirst();
        MatchLineupResponse.PlayerResponse substitute = response.home().substitutes().getFirst();
        assertThat(starter.photo()).isEqualTo("player-photo");
        assertThat(starter.goals()).singleElement()
                .extracting(MatchLineupResponse.GoalResponse::type)
                .isEqualTo(MatchLineupResponse.GoalType.NORMAL);
        assertThat(starter.cards()).singleElement()
                .extracting(MatchLineupResponse.CardResponse::type)
                .isEqualTo(MatchLineupResponse.CardType.YELLOW);
        assertThat(starter.substitutions()).singleElement()
                .extracting(MatchLineupResponse.SubstitutionResponse::direction)
                .isEqualTo(MatchLineupResponse.SubstitutionDirection.OUT);
        assertThat(substitute.assists()).singleElement()
                .extracting(MatchLineupResponse.AssistResponse::scorerPlayerId)
                .isEqualTo(1L);
        assertThat(substitute.substitutions()).singleElement()
                .extracting(MatchLineupResponse.SubstitutionResponse::direction)
                .isEqualTo(MatchLineupResponse.SubstitutionDirection.IN);
    }

    @Test
    @DisplayName("양 팀 라인업을 처음 저장한 경우에만 공개 이벤트를 발행한다")
    void publishesLineupAvailabilityOnlyOnFirstSave() {
        matchRepository.save(createMatch());
        given(lineupClient.getLineups(MATCH_ID)).willReturn(createLineups());
        given(lineupReferenceSyncService.syncApiReferences(anyList())).willReturn(createReferences());
        given(lineupReferenceQueryService.load(anyList())).willReturn(createReferences());

        matchLineupService.backfillLineup(MATCH_ID);
        matchLineupService.backfillLineup(MATCH_ID);

        assertThat(applicationEvents.stream(MatchLineupService.LineupAvailable.class))
                .containsExactly(new MatchLineupService.LineupAvailable(MATCH_ID));
        assertThat(matchLineupRepository.findAllByMatchId(MATCH_ID)).hasSize(2);
        assertThat(lineupPlayerRepository.findAll()).hasSize(4);
        assertThat(matchRepository.findById(MATCH_ID).orElseThrow().getLineupSyncStatus())
                .isEqualTo("completed");
        then(lineupReferenceSyncService).should().syncApiReferences(anyList());
    }

    @Test
    @DisplayName("배치 백필에서 라인업을 찾지 못하면 미완료 결과를 반환한다")
    void returnsIncompleteWhenBackfillLineupIsUnavailable() {
        matchRepository.save(createMatch());
        given(lineupClient.getLineups(MATCH_ID)).willReturn(List.of());
        given(lineupReferenceSyncService.syncApiReferences(anyList())).willReturn(
                new LineupReferenceData(Map.of(), Map.of()));

        boolean completed = matchLineupService.backfillLineup(MATCH_ID);

        assertThat(completed).isFalse();
        assertThat(matchLineupRepository.findAllByMatchId(MATCH_ID)).isEmpty();
        assertThat(lineupPlayerRepository.findAll()).isEmpty();
        assertThat(matchRepository.findById(MATCH_ID).orElseThrow().getLineupSyncStatus())
                .isEqualTo("pending");
        then(lineupReferenceSyncService).shouldHaveNoInteractions();
    }

    private Match createMatch() {
        return Match.create(
                MATCH_ID,
                LocalDateTime.of(2026, 10, 13, 20, 0),
                "NS",
                "Regular Season - 8",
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

    private List<LineupApiResponse.Response> createLineups() {
        return List.of(
                new LineupApiResponse.Response(
                        new LineupApiResponse.Team(33L, "Manchester United", "home-logo"),
                        "3-4-2-1",
                        new LineupApiResponse.Coach(100L, "Home Coach", "home-coach-photo"),
                        List.of(lineupPlayer(1L, "Home Starter", 10, "F", "4:1")),
                        List.of(lineupPlayer(2L, "Home Substitute", 20, "M", null))
                ),
                new LineupApiResponse.Response(
                        new LineupApiResponse.Team(40L, "Liverpool", "away-logo"),
                        "4-3-3",
                        new LineupApiResponse.Coach(200L, "Away Coach", "away-coach-photo"),
                        List.of(lineupPlayer(3L, "Away Starter", 9, "F", "4:2")),
                        List.of(lineupPlayer(4L, "Away Substitute", 21, "D", null))
                )
        );
    }

    private List<MatchLineup> saveLineups() {
        return matchLineupRepository.saveAll(List.of(
                MatchLineup.create(MATCH_ID, "home", 33L, "3-4-2-1", 100L),
                MatchLineup.create(MATCH_ID, "away", 40L, "4-3-3", 200L)
        ));
    }

    private void saveLineupPlayers(List<MatchLineup> lineups) {
        MatchLineup home = lineups.stream()
                .filter(lineup -> "home".equals(lineup.getTeamType()))
                .findFirst()
                .orElseThrow();
        MatchLineup away = lineups.stream()
                .filter(lineup -> "away".equals(lineup.getTeamType()))
                .findFirst()
                .orElseThrow();
        lineupPlayerRepository.saveAll(List.of(
                LineupPlayer.create(home.getId(), 1L, "Home Starter", 10, "F", "4:1", "starter", 0),
                LineupPlayer.create(home.getId(), 2L, "Home Substitute", 20, "M", null, "substitute", 0),
                LineupPlayer.create(away.getId(), 3L, "Away Starter", 9, "F", "4:2", "starter", 0),
                LineupPlayer.create(away.getId(), 4L, "Away Substitute", 21, "D", null, "substitute", 0)
        ));
    }

    private LineupReferenceData createReferences() {
        return new LineupReferenceData(
                Map.of(
                        33L, Team.create(33L, "Manchester United", "home-r2-logo", null, null, null, null),
                        40L, Team.create(40L, "Liverpool", "away-r2-logo", null, null, null, null)
                ),
                Map.of(
                        100L, Coach.create(100L, 33L, "Home Coach"),
                        200L, Coach.create(200L, 40L, "Away Coach")
                )
        );
    }

    private LineupApiResponse.LineupPlayer lineupPlayer(
            Long playerId,
            String name,
            Integer number,
            String position,
            String grid
    ) {
        return new LineupApiResponse.LineupPlayer(
                new LineupApiResponse.Player(playerId, name, number, position, grid)
        );
    }

    private void assertAvailableLineup(MatchLineupResponse response) {
        assertThat(response.matchId()).isEqualTo(MATCH_ID);
        assertThat(response.lineupStatus()).isEqualTo(MatchLineupResponse.LineupStatus.AVAILABLE);
        assertThat(response.home().teamId()).isEqualTo(33L);
        assertThat(response.home().formation()).isEqualTo("3-4-2-1");
        assertThat(response.home().startPlayers()).singleElement().satisfies(player -> {
            assertThat(player.playerId()).isEqualTo(1L);
            assertThat(player.name()).isEqualTo("Home Starter");
        });
        assertThat(response.home().substitutes()).singleElement()
                .extracting(MatchLineupResponse.PlayerResponse::playerId)
                .isEqualTo(2L);
        assertThat(response.away().teamId()).isEqualTo(40L);
        assertThat(response.away().formation()).isEqualTo("4-3-3");
        assertThat(response.away().startPlayers()).singleElement()
                .extracting(MatchLineupResponse.PlayerResponse::playerId)
                .isEqualTo(3L);
        assertThat(response.away().substitutes()).singleElement()
                .extracting(MatchLineupResponse.PlayerResponse::playerId)
                .isEqualTo(4L);
    }
}
