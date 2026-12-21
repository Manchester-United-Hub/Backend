package backend.manuhub.coach;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CoachRepository extends JpaRepository<Coach, Long> {
    Optional<Coach> findByTeamId(Long teamId);

    // 이적한 감독의 새 소속을 지우지 않도록 지금도 해당 팀인 행만 해제한다.
    @Modifying(flushAutomatically = true)
    @Query("""
            update Coach c set c.teamId = null
            where c.teamId = :teamId and c.id <> :coachId
            """)
    void clearOtherCoachesFromTeam(@Param("teamId") Long teamId, @Param("coachId") Long coachId);
}
