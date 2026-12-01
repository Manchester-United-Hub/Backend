package backend.manuhub.lineup;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MatchLineupBackfillScheduler {

    private static final int BATCH_SIZE = 5;

    private final MatchLineupBackfillService matchLineupBackfillService;

    @Scheduled(cron = "0 */5 * * * *", zone = "Asia/Seoul")
    public void backfillLineups() {
        matchLineupBackfillService.syncOldest(BATCH_SIZE);
    }

    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void syncPreMatchLineups() {
        // 공개 시점에 맞춰 킥오프 45·30·15분 전 라인업을 확인한다.
        matchLineupBackfillService.syncPreMatchLineups();
    }
}
