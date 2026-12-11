package backend.manuhub.match.dto;

import backend.manuhub.match.Match;

import java.time.LocalDateTime;

/**
 * 라이브 페이지에 SSE로 보내는 경기 정보. 라인업을 제외한 경기 전체 상태를 담는다.
 */
public record MatchInfo(
        Long matchId,
        LocalDateTime date,
        String status,
        MatchResponse.RoundResponse round,
        MatchResponse.VenueResponse venue,
        MatchResponse.TeamResponse homeTeam,
        MatchResponse.TeamResponse awayTeam,
        MatchResponse.ScoreResponse score,
        // 진행 시간(분). 경기 전·종료 후에는 null
        Integer elapsed,
        // 추가 시간(분). 추가시간이 아니면 null (예: elapsed 45, extra 3 → 45+3분)
        Integer extra
) {
    public static MatchInfo from(Match match) {
        // 고정 정보 변환은 MatchResponse가 이미 하므로 재사용한다 (lineup은 null이라 쓰지 않는다).
        MatchResponse base = MatchResponse.from(match);

        // 종료 상태면 진행 시간은 의미가 없으므로 null로 내린다.
        boolean finished = match.isFinished();

        return new MatchInfo(
                base.matchId(),
                base.date(),
                base.status(),
                base.round(),
                base.venue(),
                base.homeTeam(),
                base.awayTeam(),
                base.score(),
                finished ? null : match.getElapsed(),
                finished ? null : match.getExtra()
        );
    }
}
