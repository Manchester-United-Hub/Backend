package backend.manuhub.coach;

import backend.manuhub.coach.dto.CoachResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CoachPersistenceService {

    private final CoachRepository coachRepository;

    @Transactional
    public CoachSyncResult upsert(CoachResponse response) {
        // 이전 감독의 프로필과 과거 라인업 참조를 남기고 현재 소속만 해제한다.
        coachRepository.clearOtherCoachesFromTeam(response.teamId(), response.id());
        Coach receivedCoach = toEntity(response);
        Coach savedCoach = coachRepository.findById(response.id())
                .map(existing -> {
                    existing.updateProfile(receivedCoach);
                    return existing;
                })
                .orElseGet(() -> coachRepository.save(receivedCoach));

        return new CoachSyncResult(
                savedCoach,
                new CoachImageTarget(response.id(), response.photo(), savedCoach.getPhoto())
        );
    }

    private Coach toEntity(CoachResponse response) {
        return Coach.create(
                response.id(),
                response.teamId(),
                response.name(),
                null,
                response.birthDate(),
                response.birthPlace(),
                response.appointmentDate(),
                response.contractEndDate(),
                response.nationality(),
                response.careers()
        );
    }
}
